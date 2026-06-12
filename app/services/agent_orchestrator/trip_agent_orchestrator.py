"""Trip agent orchestrator (Route A: in-process orchestration)."""

from __future__ import annotations

import time
import uuid
from concurrent.futures import ThreadPoolExecutor, TimeoutError
from dataclasses import dataclass
from typing import Any, Callable, Optional

from fastapi import HTTPException
from sqlalchemy.orm import Session

from app.models.trip import GenerateTripRequest, GenerateTripResponse


@dataclass
class ToolPolicy:
    """Execution policy for one orchestrator tool."""

    timeout_ms: int = 3000
    max_retry: int = 1
    retry_backoff_ms: int = 100
    fail_policy: str = "abort"  # abort | fallback | skip
    enforce_timeout: bool = False


@dataclass
class ToolResult:
    """Standardized tool result structure."""

    ok: bool
    data: Any = None
    error: Optional[str] = None
    meta: Optional[dict[str, Any]] = None


class TripAgentOrchestrator:
    """Coordinates the trip generation workflow using tool contracts."""

    def __init__(
        self,
        route_debug: Optional[Callable[[str, str], None]] = None,
        max_steps: int = 8,
        max_tool_calls: int = 12,
        max_total_latency_ms: int = 60000,
    ) -> None:
        self.route_debug = route_debug
        self.max_steps = max_steps
        self.max_tool_calls = max_tool_calls
        self.max_total_latency_ms = max_total_latency_ms

    def _log(self, message: str, level: str = "info") -> None:
        if self.route_debug is not None:
            self.route_debug(message, level=level)

    def _build_policy(self, policy: Optional[ToolPolicy]) -> ToolPolicy:
        return policy or ToolPolicy()

    def _execute_tool(
        self,
        tool_name: str,
        func: Callable[..., Any],
        trace: list[dict[str, Any]],
        start_ts: float,
        tool_calls: int,
        policy: Optional[ToolPolicy] = None,
        **kwargs: Any,
    ) -> tuple[ToolResult, int]:
        policy = self._build_policy(policy)
        if tool_calls >= self.max_tool_calls:
            raise RuntimeError(
                f"工具调用超限: {tool_calls}/{self.max_tool_calls}"
            )

        elapsed_ms = int((time.time() - start_ts) * 1000)
        if elapsed_ms >= self.max_total_latency_ms:
            raise RuntimeError(
                f"编排总超时: {elapsed_ms}ms/{self.max_total_latency_ms}ms"
            )

        attempts = max(1, policy.max_retry + 1)
        last_error = None
        for attempt in range(1, attempts + 1):
            call_start = time.time()
            executor = None
            try:
                if policy.enforce_timeout and policy.timeout_ms > 0:
                    executor = ThreadPoolExecutor(max_workers=1, thread_name_prefix=f"{tool_name}_timeout")
                    future = executor.submit(func, **kwargs)
                    try:
                        data = future.result(timeout=policy.timeout_ms / 1000.0)
                    except TimeoutError:
                        future.cancel()
                        latency_ms = int((time.time() - call_start) * 1000)
                        error = f"tool timeout: {tool_name} exceeded {policy.timeout_ms}ms"
                        trace.append(
                            {
                                "tool": tool_name,
                                "ok": False,
                                "attempt": attempt,
                                "latency_ms": latency_ms,
                                "error": error,
                                "timeout_ms": policy.timeout_ms,
                            }
                        )
                        return (
                            ToolResult(
                                ok=False,
                                error=error,
                                meta={
                                    "attempt": attempt,
                                    "fail_policy": policy.fail_policy,
                                    "timed_out": True,
                                    "latency_ms": latency_ms,
                                },
                            ),
                            tool_calls + 1,
                        )
                    finally:
                        executor.shutdown(wait=False, cancel_futures=True)
                        executor = None
                else:
                    data = func(**kwargs)
                latency_ms = int((time.time() - call_start) * 1000)
                result = ToolResult(
                    ok=True,
                    data=data,
                    meta={"attempt": attempt, "latency_ms": latency_ms},
                )
                trace.append(
                    {
                        "tool": tool_name,
                        "ok": True,
                        "attempt": attempt,
                        "latency_ms": latency_ms,
                    }
                )
                return result, tool_calls + 1
            except Exception as exc:
                last_error = str(exc)
                latency_ms = int((time.time() - call_start) * 1000)
                trace.append(
                    {
                        "tool": tool_name,
                        "ok": False,
                        "attempt": attempt,
                        "latency_ms": latency_ms,
                        "error": last_error,
                    }
                )
                if attempt < attempts:
                    time.sleep(policy.retry_backoff_ms / 1000.0)
            finally:
                if executor is not None:
                    executor.shutdown(wait=False, cancel_futures=True)

        return (
            ToolResult(
                ok=False,
                error=last_error or "unknown tool error",
                meta={"attempt": attempts, "fail_policy": policy.fail_policy},
            ),
            tool_calls + 1,
        )

    def _validate_trip_data(self, trip_data: dict[str, Any]) -> None:
        required_fields = ["startDate", "endDate", "items"]
        for field in required_fields:
            if field not in trip_data:
                raise ValueError(f"trip_data 缺少必填字段: {field}")

        items = trip_data.get("items")
        if not isinstance(items, list):
            raise ValueError("trip_data.items 必须是数组")

        for idx, item in enumerate(items):
            if not isinstance(item, dict):
                raise ValueError(f"trip_data.items[{idx}] 必须是对象")
            if "placeName" not in item:
                raise ValueError(f"trip_data.items[{idx}] 缺少 placeName")
            duration = item.get("duration")
            if duration is not None and duration < 0:
                raise ValueError(f"trip_data.items[{idx}] duration 不能小于0")

    def run(
        self,
        db: Session,
        request: GenerateTripRequest,
        tool_get_user_context: Callable[..., dict[str, Any]],
        tool_get_today_intake: Callable[..., float],
        tool_generate_trip_data: Callable[..., dict[str, Any]],
        tool_persist_trip: Callable[..., GenerateTripResponse],
        legacy_fallback: Optional[Callable[[], GenerateTripResponse]] = None,
    ) -> GenerateTripResponse:
        request_id = uuid.uuid4().hex[:12]
        trace: list[dict[str, Any]] = []
        tool_calls = 0
        start_ts = time.time()

        self._log(
            f"[trip-agent] request_id={request_id} 开始编排 user_id={request.userId}"
        )

        try:
            context_result, tool_calls = self._execute_tool(
                "tool_get_user_context",
                tool_get_user_context,
                trace,
                start_ts,
                tool_calls,
                policy=ToolPolicy(timeout_ms=800, max_retry=0, fail_policy="fallback"),
                db=db,
                request=request,
            )
            if not context_result.ok:
                raise RuntimeError(context_result.error or "读取用户上下文失败")
            context = context_result.data

            intake_result, tool_calls = self._execute_tool(
                "tool_get_today_intake",
                tool_get_today_intake,
                trace,
                start_ts,
                tool_calls,
                policy=ToolPolicy(timeout_ms=800, max_retry=0, fail_policy="fallback"),
                db=db,
                user_id=request.userId,
            )
            if not intake_result.ok:
                raise RuntimeError(intake_result.error or "读取摄入热量失败")
            total_calories_intake = intake_result.data

            trip_result, tool_calls = self._execute_tool(
                "tool_generate_trip_data",
                tool_generate_trip_data,
                trace,
                start_ts,
                tool_calls,
                policy=ToolPolicy(
                    timeout_ms=45000,
                    max_retry=0,
                    retry_backoff_ms=150,
                    fail_policy="fallback",
                    enforce_timeout=True,
                ),
                query=request.query,
                preferences=context["preferences"],
                calories_intake=total_calories_intake,
                user_location=context["user_location"],
                user_id=request.userId,
                user_weight_kg=context.get("user_weight"),
            )
            if not trip_result.ok:
                raise RuntimeError(trip_result.error or "AI生成计划失败")

            trip_data = trip_result.data
            self._validate_trip_data(trip_data)

            persist_result, tool_calls = self._execute_tool(
                "tool_persist_trip",
                tool_persist_trip,
                trace,
                start_ts,
                tool_calls,
                policy=ToolPolicy(timeout_ms=3000, max_retry=0, fail_policy="fallback"),
                db=db,
                request=request,
                trip_data=trip_data,
                user_weight=context["user_weight"],
                user_location=context["user_location"],
            )
            if not persist_result.ok:
                raise RuntimeError(persist_result.error or "落库失败")

            elapsed_ms = int((time.time() - start_ts) * 1000)
            self._log(
                f"[trip-agent] request_id={request_id} 编排成功 elapsed_ms={elapsed_ms} trace={trace}"
            )
            # 在响应中附加 Agent 执行追踪信息
            response = persist_result.data
            response.flowType = "agent"
            if response.data:
                response.data.agentTrace = trace
            print(f"[Agent执行完成] request_id={request_id} 耗时={elapsed_ms}ms 步骤数={len(trace)}")
            return response

        except Exception as exc:
            elapsed_ms = int((time.time() - start_ts) * 1000)
            self._log(
                f"[trip-agent] request_id={request_id} 编排失败 elapsed_ms={elapsed_ms} error={exc} trace={trace}",
                level="error",
            )
            if legacy_fallback is not None:
                self._log(
                    f"[trip-agent] request_id={request_id} 触发降级到legacy流程",
                    level="warning",
                )
                return legacy_fallback()
            raise HTTPException(status_code=500, detail=f"Agent编排失败: {exc}")
