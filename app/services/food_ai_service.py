"""
菜品分析 AI 服务 - 从 ai_service.py 拆分

职责：仅负责菜品分析/识别/餐前餐后对比（豆包AI），不初始化通义千问
调用方：food_service.py
"""
from app.services.ai_service import _get_prompt_tpl_service,_log_ai_call
import os
import logging
from typing import Optional,List,Tuple
logger = logging.getLogger(__name__)

import json
import re
import base64
import time
import tempfile
import logging
from typing import List, Optional, Tuple, Dict
from concurrent.futures import ThreadPoolExecutor, as_completed


# 尝试导入火山引擎SDK（可选）
try:
    from volcenginesdkarkruntime import Ark
    ARK_AVAILABLE = True
except ImportError:
    try:
        from volcengine.ark import Ark
        ARK_AVAILABLE = True
    except ImportError:
        ARK_AVAILABLE = False

import dashscope


class FoodAIService():
    """
    菜品分析专用 AI 服务

    只初始化豆包AI（ark_client），通义千问仍需初始化（dashscope.api_key 为全局设置）。
    继承 AIService 的所有菜品分析方法：
    - analyze_food_nutrition
    - recognize_menu_image
    - extract_before_meal_features
    - compare_before_after_meal
    及其所有私有辅助方法。
    """

    def __init__(self):
        # dashscope 需要设置（AIService 父类方法中有用到 Generation.call）
        dashscope_api_key = os.getenv("DASHSCOPE_API_KEY")
        if dashscope_api_key:
            dashscope.api_key = dashscope_api_key

        # 初始化豆包AI
        self.ark_client = None
        if ARK_AVAILABLE:
            ark_api_key = os.getenv("ARK_API_KEY")
            if ark_api_key:
                try:
                    self.ark_client = Ark(
                        base_url='https://ark.cn-beijing.volces.com/api/v3',
                        api_key=ark_api_key,
                    )
                    print("✓ 火山引擎豆包AI初始化成功")
                except Exception as e:
                    print(f"警告: 火山引擎豆包AI初始化失败: {e}")
            else:
                print("警告: 未设置ARK_API_KEY，菜单识别功能将不可用")

        # 不初始化地理编码器（菜品分析不需要）
        self.geocoder = None


    def analyze_food_nutrition(self, food_name: str, user_id: Optional[int] = None) -> dict:
        """
        分析菜品营养成分（RAG主值 + LLM补充）

        先通过营养库RAG获取每100g营养主值，再调用LLM补充推荐/过敏原等解释字段。
        当RAG无命中时，自动回退到LLM估算数值。

        Args:
            food_name: 菜品名称
            user_id: 用户ID（用于AI调用日志）

        Returns:
            包含营养数据的字典

        Raises:
            ValueError: 如果豆包AI未初始化或调用失败
        """
        if not self.ark_client:
            raise ValueError("豆包AI未初始化，请检查ARK_API_KEY环境变量")

        nutrition_context = ""
        citations = []
        try:
            from app.services.nutrition_rag_service import get_nutrition_rag_service
            rag_service = get_nutrition_rag_service()
            nutrition_context, citations = rag_service.get_nutrition_with_citations(food_name, top_k=3)
            if nutrition_context:
                print(f"使用了rag: 检索到营养知识上下文 ({food_name})")
            else:
                print(f"没有使用rag: 知识库未找到相关内容，回退普通LLM分析 ({food_name})")
        except Exception as e:
            print(f"没有使用rag: 检索失败，回退普通LLM分析: {e}")
            nutrition_context = ""
            citations = []

        recipe_context = ""
        recipe_citations = []
        try:
            from app.services.recipe_graph_service import get_recipe_graph_service
            recipe_service = get_recipe_graph_service()
            recipe_context, recipe_citations = recipe_service.get_recipe_with_citations(food_name, top_k=2)
        except Exception as e:
            logger.warning("菜谱图谱检索失败，跳过recipe citations: %s", e)
            recipe_context = ""
            recipe_citations = []

        llm_context = "\n\n".join([ctx for ctx in [nutrition_context, recipe_context] if ctx])
        llm_result = self._analyze_food_nutrition_with_ark(
            food_name,
            rag_context=llm_context,
            user_id=user_id,
        )
        merged_result = self._apply_rag_primary_nutrition(llm_result, citations)
        merged_result["citations"] = citations
        merged_result["recipe_citations"] = recipe_citations
        self._merge_allergens_from_recipe(merged_result, recipe_citations)
        return merged_result

    def _analyze_food_nutrition_with_ark(self, food_name: str, rag_context: str = "", user_id: Optional[int] = None) -> dict:
        """使用豆包AI分析菜品营养（Phase 38: 支持RAG上下文注入）"""
        prompt = self._build_nutrition_prompt(food_name, rag_context=rag_context)

        start_time = time.time()
        try:
            response = self.ark_client.responses.create(
                model="doubao-seed-1-6-251015",
                input=[
                    {
                        "role": "user",
                        "content": [
                            {
                                "type": "input_text",
                                "text": prompt
                            }
                        ]
                    }
                ]
            )

            # 解析响应 - 从output列表项的content[0].text获取内容
            content = None

            if hasattr(response, 'output') and response.output:
                output = response.output
                # 如果output是列表，从列表项的content[0].text获取
                if isinstance(output, list) and len(output) > 0:
                    for item in output:
                        if hasattr(item, 'content') and item.content:
                            item_content = item.content
                            # 如果content是列表，从第一个元素的text字段获取
                            if isinstance(item_content, list) and len(item_content) > 0:
                                sub_item = item_content[0]
                                if hasattr(sub_item, 'text') and sub_item.text:
                                    content = sub_item.text
                                    break
                            # 如果content是字符串，直接使用
                            elif isinstance(item_content, str):
                                content = item_content
                                break

            latency_ms = int((time.time() - start_time) * 1000)
            if content:
                result = self._parse_nutrition_response(content, food_name)
                # Phase 56: 记录成功的AI调用
                _log_ai_call(
                    call_type="food_analysis",
                    model_name="doubao-seed-1-6-251015",
                    input_summary=food_name,
                    success=True,
                    latency_ms=latency_ms,
                    user_id=user_id,
                    output_summary=f"calories={result.get('calories')}, protein={result.get('protein')}",
                )
                return result
            else:
                raise Exception("豆包AI返回空响应")

        except Exception as e:
            latency_ms = int((time.time() - start_time) * 1000)
            # Phase 56: 记录失败的AI调用
            _log_ai_call(
                call_type="food_analysis",
                model_name="doubao-seed-1-6-251015",
                input_summary=food_name,
                success=False,
                latency_ms=latency_ms,
                user_id=user_id,
                error_message=str(e),
            )
            print(f"豆包AI调用失败: {str(e)}")
            import traceback
            traceback.print_exc()
            raise

    def _build_nutrition_prompt(self, food_name: str, rag_context: str = "") -> str:
        """
        构建营养分析Prompt（含过敏原推理 + RAG上下文）

        Phase 7增强：在营养分析中同时进行隐性过敏原AI推理
        Phase 38增强：注入RAG检索的营养知识上下文，提升数据准确性
        Phase 57增强：使用Few-shot Prompt模板服务构建prompt
        """
        # Phase 57: 尝试使用模板服务构建prompt
        tpl_svc = _get_prompt_tpl_service()
        if tpl_svc is not None:
            try:
                rag_section = ""
                if rag_context:
                    rag_section = f"\n\n{rag_context}\n\n重要：请优先参考以上《中国食物成分表》数据给出营养分析，确保数据尽量准确。\n"
                rendered = tpl_svc.render_prompt("food_analysis", variables={
                    "food_name": food_name,
                    "rag_context": rag_section,
                })
                # 将few-shot示例内联到prompt文本中（豆包AI使用单prompt模式）
                parts = [rendered["system_prompt"], ""]
                for i in range(0, len(rendered["few_shot_messages"]), 2):
                    user_msg = rendered["few_shot_messages"][i]["content"]
                    asst_msg = rendered["few_shot_messages"][i + 1]["content"] if i + 1 < len(rendered["few_shot_messages"]) else ""
                    parts.append(f"示例输入：{user_msg}")
                    parts.append(f"示例输出：{asst_msg}")
                    parts.append("")
                parts.append(rendered["user_prompt"])
                return "\n".join(parts)
            except Exception as e:
                logger.warning(f"模板服务渲染food_analysis失败，回退硬编码: {e}")

        # 回退：原始硬编码prompt
        rag_section = ""
        if rag_context:
            rag_section = f"""\n\n{rag_context}\n\n重要：请优先参考以上《中国食物成分表》数据给出营养分析，确保数据尽量准确。\n"""

        prompt = f"""请分析菜品"{food_name}"的营养成分和可能的过敏原，并以JSON格式返回。
{rag_section}
要求：
1. 估算每100克的营养数据
2. 给出减脂人群的饮食建议
3. 分析该菜品可能包含的八大类过敏原（乳制品、鸡蛋、鱼类、甲壳类、花生、树坚果、小麦、大豆）
4. 特别注意推理隐性过敏原
5. 只返回JSON，不要其他解释
6. 如果有参考数据，营养数值应与参考数据接近
7. 列出该食材/菜品在2-4种不同烹饪方式下的热量和脂肪对比

八大类过敏原代码对照：
- milk: 乳制品  - egg: 鸡蛋  - fish: 鱼类  - shellfish: 甲壳类
- peanut: 花生  - tree_nut: 树坚果  - wheat: 小麦  - soy: 大豆

返回格式：
{{
    "calories": 热量数值, "protein": 蛋白质数值, "fat": 脂肪数值, "carbs": 碳水数值,
    "recommendation": "建议", "allergens": ["代码"], "allergen_reasoning": "推理说明",
    "cooking_method_comparisons": [{{"method": "方式", "calories": 数值, "fat": 数值, "description": "说明"}}]
}}

现在请分析"{food_name}"："""

        return prompt

    def _apply_rag_primary_nutrition(self, llm_result: dict, citations: List[dict]) -> dict:
        """
        RAG主值策略：
        - 命中高置信RAG时，数值字段以RAG为主（LLM保留解释字段）；
        - 无可靠RAG时，回退LLM数值。
        """
        valid = [c for c in citations if isinstance(c, dict)]
        if not valid:
            llm_result["fusion_strategy"] = "llm_fallback"
            return llm_result

        def _distance(item: dict) -> float:
            d = item.get("distance")
            return float(d) if isinstance(d, (int, float)) else float("inf")

        best = min(valid, key=_distance)
        best_distance = _distance(best)
        if best_distance > 1.2:
            llm_result["fusion_strategy"] = "llm_fallback"
            llm_result["fusion_reference"] = {
                "entry": best.get("entry"),
                "source": best.get("source"),
                "distance": best.get("distance"),
            }
            return llm_result

        for field in ("calories", "protein", "fat", "carbs"):
            rag_v = best.get(field)
            if isinstance(rag_v, (int, float)):
                llm_result[field] = round(float(rag_v), 2)

        llm_result["fusion_strategy"] = "rag_primary_llm_enhance"
        llm_result["fusion_reference"] = {
            "entry": best.get("entry"),
            "source": best.get("source"),
            "distance": best.get("distance"),
        }
        return llm_result

    def _merge_allergens_from_recipe(self, result: dict, recipe_citations: List[dict]) -> None:
        """用菜谱图谱结果补充LLM过敏原（不覆盖已有高置信输出）。"""
        if not recipe_citations:
            return
        existing = result.get("allergens") or []
        existing_set = {
            str(x).strip().lower()
            for x in existing
            if isinstance(x, str) and str(x).strip()
        }
        for item in recipe_citations:
            if not isinstance(item, dict):
                continue
            for code in item.get("allergen_codes", []):
                if isinstance(code, str) and code.strip():
                    existing_set.add(code.strip().lower())
        result["allergens"] = sorted(existing_set)

    def _parse_nutrition_response(self, content: str, food_name: str) -> dict:
        """
        解析AI返回的营养数据（含过敏原推理）

        Phase 7增强：解析AI返回的过敏原推理结果
        """
        try:
            # 尝试从内容中提取JSON
            # 有时AI会返回带有额外文字的内容，需要提取JSON部分
            json_start = content.find('{')
            json_end = content.rfind('}') + 1

            if json_start != -1 and json_end > json_start:
                json_str = content[json_start:json_end]
                data = json.loads(json_str)

                # 确保所有必需字段存在（包括过敏原字段）
                result = {
                    "name": food_name,
                    "calories": float(data.get("calories", 150.0)),
                    "protein": float(data.get("protein", 10.0)),
                    "fat": float(data.get("fat", 8.0)),
                    "carbs": float(data.get("carbs", 15.0)),
                    "recommendation": data.get("recommendation", "营养数据仅供参考"),
                    # Phase 7: 过敏原推理字段
                    "allergens": data.get("allergens", []),
                    "allergen_reasoning": data.get("allergen_reasoning", ""),
                    # Phase 50: 烹饪方式热量差异对比
                    "cooking_method_comparisons": data.get("cooking_method_comparisons", [])
                }

                # 验证过敏原代码是否为有效的八大类
                valid_allergen_codes = {"milk", "egg", "fish", "shellfish", "peanut", "tree_nut", "wheat", "soy"}
                if result["allergens"]:
                    # 过滤掉无效的过敏原代码
                    result["allergens"] = [
                        a for a in result["allergens"]
                        if isinstance(a, str) and a.lower() in valid_allergen_codes
                    ]
                    # 统一转为小写
                    result["allergens"] = [a.lower() for a in result["allergens"]]

                return result
            else:
                raise ValueError("未找到JSON数据")

        except Exception as e:
            print(f"解析AI响应失败: {str(e)}")
            print(f"原始内容: {content}")
            return self._get_default_nutrition(food_name)

    def _get_default_nutrition(self, food_name: str) -> dict:
        """返回默认营养数据（当AI调用失败时）"""
        return {
            "name": food_name,
            "calories": 0.0,
            "protein": 0.0,
            "fat": 0.0,
            "carbs": 0.0,
            "recommendation": f"{food_name}的营养数据暂时无法获取，建议适量食用。",
            # Phase 7: 过敏原推理字段（默认值）
            "allergens": [],
            "allergen_reasoning": "",
            # Phase 50: 烹饪方式对比（默认值）
            "cooking_method_comparisons": []
        }


    def recognize_menu_image(self, image_file, health_goal: Optional[str] = None, user_id: Optional[int] = None) -> List[dict]:
        """
        识别菜单图片中的菜品

        Args:
            image_file: 图片文件对象
            health_goal: 用户健康目标（用于生成推荐理由）
            user_id: 用户ID（用于AI调用日志）

        Returns:
            菜品列表，每个菜品包含营养数据和推荐信息
        """
        try:
            # 读取图片文件（确保从文件开头读取）
            if hasattr(image_file, 'seek'):
                image_file.seek(0)
            image_bytes = image_file.read()

            # 将图片转换为base64
            image_base64 = base64.b64encode(image_bytes).decode('utf-8')

            dish_names = self._extract_dish_names_from_image(image_base64)

            if not dish_names:
                return []

            # 并发分析每个菜品的营养成分
            dishes = []

            def process_dish(dish_name: str) -> dict:
                """处理单个菜品：分析营养并生成推荐"""
                try:
                    # 获取营养数据
                    nutrition_data = self.analyze_food_nutrition(dish_name, user_id=user_id)

                    # 根据健康目标生成推荐理由
                    is_recommended, reason = self._generate_recommendation(
                        nutrition_data,
                        health_goal
                    )

                    return {
                        "name": dish_name,
                        "calories": nutrition_data["calories"],
                        "protein": nutrition_data["protein"],
                        "fat": nutrition_data["fat"],
                        "carbs": nutrition_data["carbs"],
                        "citations": nutrition_data.get("citations", []),
                        "recipe_citations": nutrition_data.get("recipe_citations", []),
                        "isRecommended": is_recommended,
                        "reason": reason
                    }
                except Exception as e:
                    print(f"分析菜品 {dish_name} 失败: {str(e)}")
                    # 返回基础信息，避免整个请求失败
                    return {
                        "name": dish_name,
                        "calories": 0.0,
                        "protein": 0.0,
                        "fat": 0.0,
                        "carbs": 0.0,
                        "citations": [],
                        "recipe_citations": [],
                        "isRecommended": False,
                        "reason": f"分析失败: {str(e)}"
                    }

            # 使用线程池并发处理
            with ThreadPoolExecutor(max_workers=min(len(dish_names), 5)) as executor:
                # 提交所有任务
                future_to_dish = {
                    executor.submit(process_dish, dish_name): dish_name
                    for dish_name in dish_names
                }

                # 收集结果（保持原始顺序）
                dish_results = {}
                for future in as_completed(future_to_dish):
                    dish_name = future_to_dish[future]
                    try:
                        dish_results[dish_name] = future.result()
                    except Exception as e:
                        print(f"处理菜品 {dish_name} 时出错: {str(e)}")
                        dish_results[dish_name] = {
                            "name": dish_name,
                            "calories": 0.0,
                            "protein": 0.0,
                            "fat": 0.0,
                            "carbs": 0.0,
                            "citations": [],
                            "recipe_citations": [],
                            "isRecommended": False,
                            "reason": f"处理失败: {str(e)}"
                        }

                # 按照原始顺序返回结果
                dishes = [dish_results[dish_name] for dish_name in dish_names]

            return dishes

        except Exception as e:
            print(f"识别菜单图片失败: {str(e)}")
            raise Exception(f"识别菜单失败: {str(e)}")

    def _extract_dish_names_from_image(self, image_base64: str) -> List[str]:
        """
        从图片中提取菜名列表（使用豆包AI）

        Args:
            image_base64: base64编码的图片

        Returns:
            菜名列表

        Raises:
            ValueError: 如果豆包AI未初始化或调用失败
        """
        if not self.ark_client:
            raise ValueError("豆包AI未初始化，请检查ARK_API_KEY环境变量")

        return self._extract_dish_names_with_ark(image_base64)

    def _extract_dish_names_with_ark(self, image_base64: str) -> List[str]:
        """使用豆包AI识别菜单图片（Phase 57: 支持模板服务）"""
        _recog_start = time.time()
        try:
            # 构建base64 data URI（尝试使用data URI格式）
            image_data_uri = f"data:image/jpeg;base64,{image_base64}"

            # Phase 57: 尝试使用模板服务构建prompt
            prompt = None
            tpl_svc = _get_prompt_tpl_service()
            if tpl_svc is not None:
                try:
                    rendered = tpl_svc.render_prompt("menu_recognition", variables={})
                    prompt = rendered["user_prompt"]
                except Exception as e:
                    logger.warning(f"模板服务渲染menu_recognition失败，回退硬编码: {e}")

            if prompt is None:
                prompt = """请识别这张菜单图片中的所有菜品名称，并以JSON数组格式返回。

要求：
1. 只返回菜品名称，不要价格、描述等其他信息
2. 如果图片不是菜单，返回空数组 []
3. 只返回JSON数组，不要其他解释

返回格式：
["菜品1", "菜品2", "菜品3"]

示例：
["宫保鸡丁", "麻婆豆腐", "鱼香肉丝"]"""

            response = self.ark_client.responses.create(
                model="doubao-seed-1-6-251015",
                input=[
                    {
                        "role": "user",
                        "content": [
                            {
                                "type": "input_image",
                                "image_url": image_data_uri  # 使用base64 data URI
                            },
                            {
                                "type": "input_text",
                                "text": prompt
                            }
                        ]
                    }
                ]
            )

            # 解析响应 - 从output列表项的content[0].text获取内容
            content = None

            if hasattr(response, 'output') and response.output:
                output = response.output
                # 如果output是列表，从列表项的content[0].text获取
                if isinstance(output, list) and len(output) > 0:
                    for item in output:
                        if hasattr(item, 'content') and item.content:
                            item_content = item.content
                            # 如果content是列表，从第一个元素的text字段获取
                            if isinstance(item_content, list) and len(item_content) > 0:
                                sub_item = item_content[0]
                                if hasattr(sub_item, 'text') and sub_item.text:
                                    content = sub_item.text
                                    break

            _recog_latency = int((time.time() - _recog_start) * 1000)
            if content:
                print(content)
                dish_names = self._parse_dish_names_from_content(content)
                # Phase 56: 记录成功的AI调用
                _log_ai_call(
                    call_type="menu_recognition",
                    model_name="doubao-seed-1-6-251015",
                    input_summary="菜单图片识别",
                    success=True,
                    latency_ms=_recog_latency,
                    output_summary=f"识别到{len(dish_names)}个菜品: {', '.join(dish_names[:5])}",
                )
                return dish_names
            else:
                raise Exception("无法从响应中提取内容")

        except Exception as e:
            _recog_latency = int((time.time() - _recog_start) * 1000)
            # Phase 56: 记录失败的AI调用
            _log_ai_call(
                call_type="menu_recognition",
                model_name="doubao-seed-1-6-251015",
                input_summary="菜单图片识别",
                success=False,
                latency_ms=_recog_latency,
                error_message=str(e),
            )
            print(f"豆包AI识别失败: {str(e)}")
            import traceback
            traceback.print_exc()
            raise

    def _parse_dish_names_from_content(self, content) -> List[str]:
        """从AI响应内容中解析菜名列表"""
        try:
            # content应该是JSON数组字符串，例如：'["小炒黄牛肉","韭菜炒鸡蛋",...]'
            if isinstance(content, str):
                content = content.strip()
                json_start = content.find('[')
                json_end = content.rfind(']') + 1

                if json_start != -1 and json_end > json_start:
                    json_str = content[json_start:json_end]
                    dish_names = json.loads(json_str)
                else:
                    return []
            else:
                return []

            # 确保返回的是列表并过滤无效值
            if isinstance(dish_names, list):
                dish_names = [
                    name.strip()
                    for name in dish_names
                    if name and isinstance(name, str) and name.strip()
                ]
                return dish_names
            else:
                return []

        except Exception as e:
            print(f"解析菜名失败: {str(e)}")
            return []


    def extract_before_meal_features(self, image_base64: str, user_id: Optional[int] = None) -> dict:
        """
        从餐前图片中提取特征信息（菜品识别、份量估算、热量估算）

        Phase 11: 餐前图片特征提取

        Args:
            image_base64: base64编码的图片

        Returns:
            包含菜品特征的字典：
            {
                "dishes": [
                    {
                        "name": "菜品名称",
                        "estimated_weight": 200,  # 估算重量（g）
                        "estimated_calories": 500,  # 估算热量（kcal）
                        "estimated_protein": 25.0,  # 估算蛋白质（g）
                        "estimated_fat": 30.0,  # 估算脂肪（g）
                        "estimated_carbs": 15.0  # 估算碳水化合物（g）
                    }
                ],
                "total_estimated_calories": 580,
                "total_estimated_protein": 30.0,
                "total_estimated_fat": 35.0,
                "total_estimated_carbs": 20.0
            }
        """
        if not self.ark_client:
            raise ValueError("豆包AI未初始化，请检查ARK_API_KEY环境变量")

        return self._extract_before_meal_features_with_ark(image_base64, user_id=user_id)

    def _extract_before_meal_features_with_ark(self, image_base64: str, user_id: Optional[int] = None) -> dict:
        """使用豆包AI从餐前图片提取特征（Phase 57: 支持模板服务）"""
        _bf_start = time.time()
        try:
            image_data_uri = f"data:image/jpeg;base64,{image_base64}"

            # Phase 57: 尝试使用模板服务构建prompt
            prompt = None
            tpl_svc = _get_prompt_tpl_service()
            if tpl_svc is not None:
                try:
                    rendered = tpl_svc.render_prompt("before_meal_features", variables={})
                    prompt = rendered["user_prompt"]
                except Exception as e:
                    logger.warning(f"模板服务渲染before_meal_features失败，回退硬编码: {e}")

            if prompt is None:
                prompt = """请分析这张餐前食物图片，识别图片中的所有菜品，并估算每个菜品的份量和营养成分。

要求：
1. 识别图片中所有可见的菜品
2. 根据视觉判断估算每个菜品的重量（克）
3. 根据菜品类型和重量估算热量、蛋白质、脂肪、碳水化合物
4. 计算所有菜品的总营养成分
5. 只返回JSON，不要其他解释
6. 如果图片不是食物图片，返回空dishes数组

请分析图片："""

            response = self.ark_client.responses.create(
                model="doubao-seed-1-6-251015",
                input=[
                    {
                        "role": "user",
                        "content": [
                            {
                                "type": "input_image",
                                "image_url": image_data_uri
                            },
                            {
                                "type": "input_text",
                                "text": prompt
                            }
                        ]
                    }
                ]
            )

            # 解析响应
            content = None
            if hasattr(response, 'output') and response.output:
                output = response.output
                if isinstance(output, list) and len(output) > 0:
                    for item in output:
                        if hasattr(item, 'content') and item.content:
                            item_content = item.content
                            if isinstance(item_content, list) and len(item_content) > 0:
                                sub_item = item_content[0]
                                if hasattr(sub_item, 'text') and sub_item.text:
                                    content = sub_item.text
                                    break

            if content:
                result = self._parse_before_meal_features(content)
                # 基于“估算克重 + 营养库每100g”重算餐前营养，提升总热量稳定性
                result = self._recalculate_before_meal_nutrition_from_rag(result)
                # Phase 56: 记录成功的AI调用
                _bf_latency = int((time.time() - _bf_start) * 1000)
                _log_ai_call(
                    call_type="food_analysis",
                    model_name="doubao-seed-1-6-251015",
                    input_summary="餐前图片特征提取",
                    success=True,
                    latency_ms=_bf_latency,
                    output_summary=f"dishes={len(result.get('dishes', []))}, calories={result.get('total_estimated_calories')}",
                    user_id=user_id,
                )
                return result
            else:
                raise Exception("豆包AI返回空响应")

        except Exception as e:
            # Phase 56: 记录失败的AI调用
            _bf_latency = int((time.time() - _bf_start) * 1000)
            _log_ai_call(
                call_type="food_analysis",
                model_name="doubao-seed-1-6-251015",
                input_summary="餐前图片特征提取",
                success=False,
                latency_ms=_bf_latency,
                error_message=str(e),
                user_id=user_id,
            )
            print(f"餐前图片特征提取失败: {str(e)}")
            import traceback
            traceback.print_exc()
            raise

    def _parse_before_meal_features(self, content: str) -> dict:
        """解析餐前图片特征提取结果"""
        try:
            json_start = content.find('{')
            json_end = content.rfind('}') + 1

            if json_start != -1 and json_end > json_start:
                json_str = content[json_start:json_end]
                data = json.loads(json_str)

                # 确保必需字段存在
                dishes = data.get("dishes", [])

                # 处理每个菜品
                processed_dishes = []
                for dish in dishes:
                    processed_dish = {
                        "name": dish.get("name", "未知菜品"),
                        "estimated_weight": int(dish.get("estimated_weight", 100)),
                        "estimated_calories": float(dish.get("estimated_calories", 0)),
                        "estimated_protein": float(dish.get("estimated_protein", 0)),
                        "estimated_fat": float(dish.get("estimated_fat", 0)),
                        "estimated_carbs": float(dish.get("estimated_carbs", 0))
                    }
                    processed_dishes.append(processed_dish)

                result = {
                    "dishes": processed_dishes,
                    "total_estimated_calories": float(data.get("total_estimated_calories", 0)),
                    "total_estimated_protein": float(data.get("total_estimated_protein", 0)),
                    "total_estimated_fat": float(data.get("total_estimated_fat", 0)),
                    "total_estimated_carbs": float(data.get("total_estimated_carbs", 0))
                }

                # 如果总热量为0但有菜品，重新计算
                if result["total_estimated_calories"] == 0 and processed_dishes:
                    result["total_estimated_calories"] = sum(d["estimated_calories"] for d in processed_dishes)
                    result["total_estimated_protein"] = sum(d["estimated_protein"] for d in processed_dishes)
                    result["total_estimated_fat"] = sum(d["estimated_fat"] for d in processed_dishes)
                    result["total_estimated_carbs"] = sum(d["estimated_carbs"] for d in processed_dishes)

                return result
            else:
                raise ValueError("未找到JSON数据")

        except Exception as e:
            print(f"解析餐前特征失败: {str(e)}")
            print(f"原始内容: {content}")
            # 返回空结果
            return {
                "dishes": [],
                "total_estimated_calories": 0,
                "total_estimated_protein": 0,
                "total_estimated_fat": 0,
                "total_estimated_carbs": 0
            }

    def _recalculate_before_meal_nutrition_from_rag(self, result: dict) -> dict:
        """
        用“菜品估算克重 × 营养库每100g”重算每道菜营养值。
        未命中RAG时保留LLM原始估算。
        """
        dishes = result.get("dishes", [])
        if not isinstance(dishes, list) or not dishes:
            return result

        try:
            from app.services.nutrition_rag_service import get_nutrition_rag_service
            rag_service = get_nutrition_rag_service()
        except Exception as e:
            logger.warning("餐前RAG服务初始化失败，保留LLM估算: %s", e)
            return result

        total_cal = 0.0
        total_protein = 0.0
        total_fat = 0.0
        total_carbs = 0.0

        for dish in dishes:
            if not isinstance(dish, dict):
                continue

            name = str(dish.get("name", "")).strip()
            weight = dish.get("estimated_weight", 100)
            try:
                weight = max(float(weight), 1.0)
            except (TypeError, ValueError):
                weight = 100.0

            recalculated = False
            try:
                _, citations = rag_service.get_nutrition_with_citations(name, top_k=1)
                if citations:
                    best = citations[0]
                    distance = float(best.get("distance", float("inf")))
                    if distance <= 1.2:
                        factor = weight / 100.0
                        for key in ("calories", "protein", "fat", "carbs"):
                            per_100g = best.get(key)
                            if isinstance(per_100g, (int, float)):
                                dish[f"estimated_{key}"] = round(float(per_100g) * factor, 2)
                        dish["nutrition_source"] = "rag_per_100g"
                        dish["nutrition_reference"] = {
                            "entry": best.get("entry"),
                            "source": best.get("source"),
                            "distance": distance,
                        }
                        recalculated = True
            except Exception as e:
                logger.warning("餐前RAG重算失败，dish=%s: %s", name, e)

            if not recalculated:
                dish["nutrition_source"] = dish.get("nutrition_source", "llm_estimate")

            total_cal += float(dish.get("estimated_calories", 0) or 0)
            total_protein += float(dish.get("estimated_protein", 0) or 0)
            total_fat += float(dish.get("estimated_fat", 0) or 0)
            total_carbs += float(dish.get("estimated_carbs", 0) or 0)

        result["total_estimated_calories"] = round(total_cal, 2)
        result["total_estimated_protein"] = round(total_protein, 2)
        result["total_estimated_fat"] = round(total_fat, 2)
        result["total_estimated_carbs"] = round(total_carbs, 2)
        result["calorie_estimation_strategy"] = "weight_x_rag_per_100g_with_llm_fallback"
        return result

    def compare_before_after_meal(
        self,
        before_image_base64: str,
        after_image_base64: str,
        before_features: dict
    ) -> dict:
        """
        对比餐前餐后图片，计算剩余比例

        Phase 12: 餐前餐后对比计算

        Args:
            before_image_base64: 餐前图片base64编码
            after_image_base64: 餐后图片base64编码
            before_features: 餐前图片特征（包含识别的菜品和估算热量）

        Returns:
            包含对比结果的字典：
            {
                "dishes": [
                    {
                        "name": "菜品名称",
                        "remaining_ratio": 0.25,  # 剩余比例（0-1）
                        "remaining_weight": 50  # 估算剩余重量（g）
                    }
                ],
                "overall_remaining_ratio": 0.25,  # 整体剩余比例
                "consumption_ratio": 0.75,  # 消耗比例 = 1 - 剩余比例
                "comparison_analysis": "AI对比分析说明"
            }
        """
        if not self.ark_client:
            raise ValueError("豆包AI未初始化，请检查ARK_API_KEY环境变量")

        return self._compare_before_after_meal_with_ark(
            before_image_base64,
            after_image_base64,
            before_features
        )

    def _compare_before_after_meal_with_ark(
        self,
        before_image_base64: str,
        after_image_base64: str,
        before_features: dict
    ) -> dict:
        """使用豆包AI对比餐前餐后图片（Phase 57: 支持模板服务）"""
        _cmp_start = time.time()
        try:
            before_data_uri = f"data:image/jpeg;base64,{before_image_base64}"
            after_data_uri = f"data:image/jpeg;base64,{after_image_base64}"

            # 构建餐前菜品信息文本
            before_dishes_text = ""
            if before_features and before_features.get("dishes"):
                dishes_info = []
                for dish in before_features["dishes"]:
                    name = dish.get("name", "未知菜品")
                    weight = dish.get("estimated_weight", 0)
                    calories = dish.get("estimated_calories", 0)
                    dishes_info.append(f"- {name}（估算重量：{weight}g，热量：{calories}kcal）")
                before_dishes_text = "\n".join(dishes_info)

            # Phase 57: 尝试使用模板服务构建prompt
            prompt = None
            tpl_svc = _get_prompt_tpl_service()
            if tpl_svc is not None:
                try:
                    rendered = tpl_svc.render_prompt("meal_comparison", variables={
                        "before_dishes_text": before_dishes_text if before_dishes_text else "未识别到具体菜品",
                    })
                    prompt = rendered["user_prompt"]
                except Exception as e:
                    logger.warning(f"模板服务渲染meal_comparison失败，回退硬编码: {e}")

            if prompt is None:
                prompt = f"""请对比这两张图片（餐前和餐后），分析用户吃掉了多少食物，剩余了多少。

餐前识别到的菜品信息：
{before_dishes_text if before_dishes_text else "未识别到具体菜品"}

要求：
1. 对比餐前图片（第一张）和餐后图片（第二张）
2. 估算每个菜品的剩余比例（0表示吃完，1表示没动）
3. 计算整体剩余比例
4. 给出简短的对比分析说明
5. 只返回JSON，不要其他解释

请分析图片："""

            response = self.ark_client.responses.create(
                model="doubao-seed-1-6-251015",
                input=[
                    {
                        "role": "user",
                        "content": [
                            {
                                "type": "input_text",
                                "text": "这是餐前的食物图片："
                            },
                            {
                                "type": "input_image",
                                "image_url": before_data_uri
                            },
                            {
                                "type": "input_text",
                                "text": "这是餐后的食物图片："
                            },
                            {
                                "type": "input_image",
                                "image_url": after_data_uri
                            },
                            {
                                "type": "input_text",
                                "text": prompt
                            }
                        ]
                    }
                ]
            )

            # 解析响应
            content = None
            if hasattr(response, 'output') and response.output:
                output = response.output
                if isinstance(output, list) and len(output) > 0:
                    for item in output:
                        if hasattr(item, 'content') and item.content:
                            item_content = item.content
                            if isinstance(item_content, list) and len(item_content) > 0:
                                sub_item = item_content[0]
                                if hasattr(sub_item, 'text') and sub_item.text:
                                    content = sub_item.text
                                    break

            if content:
                result = self._parse_comparison_result(content)
                # Phase 56: 记录成功的AI调用
                _cmp_latency = int((time.time() - _cmp_start) * 1000)
                _log_ai_call(
                    call_type="meal_comparison",
                    model_name="doubao-seed-1-6-251015",
                    input_summary="餐前餐后对比分析",
                    success=True,
                    latency_ms=_cmp_latency,
                    output_summary=f"remaining={result.get('overall_remaining_ratio')}",
                )
                return result
            else:
                raise Exception("豆包AI返回空响应")

        except Exception as e:
            # Phase 56: 记录失败的AI调用
            _cmp_latency = int((time.time() - _cmp_start) * 1000)
            _log_ai_call(
                call_type="meal_comparison",
                model_name="doubao-seed-1-6-251015",
                input_summary="餐前餐后对比分析",
                success=False,
                latency_ms=_cmp_latency,
                error_message=str(e),
            )
            print(f"餐前餐后对比失败: {str(e)}")
            import traceback
            traceback.print_exc()
            raise

    def _parse_comparison_result(self, content: str) -> dict:
        """解析餐前餐后对比结果"""
        try:
            json_start = content.find('{')
            json_end = content.rfind('}') + 1

            if json_start != -1 and json_end > json_start:
                json_str = content[json_start:json_end]
                data = json.loads(json_str)

                # 处理菜品剩余信息
                dishes = data.get("dishes", [])
                processed_dishes = []
                for dish in dishes:
                    processed_dish = {
                        "name": dish.get("name", "未知菜品"),
                        "remaining_ratio": float(dish.get("remaining_ratio", 0)),
                        "remaining_weight": int(dish.get("remaining_weight", 0))
                    }
                    # 确保比例在0-1范围内
                    processed_dish["remaining_ratio"] = max(0, min(1, processed_dish["remaining_ratio"]))
                    processed_dishes.append(processed_dish)

                overall_remaining_ratio = float(data.get("overall_remaining_ratio", 0))
                # 确保比例在0-1范围内
                overall_remaining_ratio = max(0, min(1, overall_remaining_ratio))

                # 计算消耗比例
                consumption_ratio = 1 - overall_remaining_ratio

                result = {
                    "dishes": processed_dishes,
                    "overall_remaining_ratio": round(overall_remaining_ratio, 4),
                    "consumption_ratio": round(consumption_ratio, 4),
                    "comparison_analysis": data.get("comparison_analysis", "对比分析完成")
                }

                return result
            else:
                raise ValueError("未找到JSON数据")

        except Exception as e:
            print(f"解析对比结果失败: {str(e)}")
            print(f"原始内容: {content}")
            # 返回默认结果（假设吃掉了一半）
            return {
                "dishes": [],
                "overall_remaining_ratio": 0.5,
                "consumption_ratio": 0.5,
                "comparison_analysis": "无法准确分析，默认估算您吃掉了约50%的食物。"
            }

    def _generate_recommendation(self, nutrition_data: dict, health_goal: Optional[str] = None) -> Tuple[bool, str]:
        """
        根据营养数据和健康目标生成推荐理由

        Args:
            nutrition_data: 营养数据字典
            health_goal: 健康目标（reduce_fat/gain_muscle/control_sugar/balanced）

        Returns:
            (是否推荐, 推荐理由)
        """
        calories = nutrition_data.get("calories", 150.0)
        protein = nutrition_data.get("protein", 10.0)
        fat = nutrition_data.get("fat", 8.0)
        carbs = nutrition_data.get("carbs", 15.0)
        dish_name = nutrition_data.get("name", "菜品")

        if not health_goal or health_goal == "balanced":
            # 均衡模式：营养均衡即可推荐
            if calories < 300 and fat < 15:
                return True, "营养均衡，适合日常食用"
            else:
                return False, "热量或脂肪含量较高，建议适量食用"

        elif health_goal == "reduce_fat":
            # 减脂模式：低热量、高蛋白、低脂肪
            if calories < 250 and protein > 15 and fat < 12:
                return True, f"蛋白质丰富、热量较低，适合您的减脂目标"
            elif calories > 400 or fat > 20:
                return False, "热量或脂肪含量较高，建议减少摄入"
            else:
                return False, "热量适中，建议控制摄入量"

        elif health_goal == "gain_muscle":
            # 增肌模式：高蛋白、适量碳水
            if protein > 20:
                return True, f"蛋白质含量高，适合增肌期食用"
            elif protein < 10:
                return False, "蛋白质含量较低，建议选择高蛋白食物"
            else:
                return True, "蛋白质含量适中，可以适量食用"

        elif health_goal == "control_sugar":
            # 控糖模式：低碳水
            if carbs < 20:
                return True, f"碳水化合物含量低，适合控糖饮食"
            elif carbs > 40:
                return False, "碳水化合物含量较高，建议减少摄入"
            else:
                return False, "碳水化合物含量适中，建议适量食用"

        else:
            # 默认推荐
            return True, nutrition_data.get("recommendation", "营养数据仅供参考")

_food_ai_service_instance = None


def get_food_ai_service() -> FoodAIService:
    global _food_ai_service_instance
    if _food_ai_service_instance is None:
        _food_ai_service_instance = FoodAIService()
    return _food_ai_service_instance
