"""
Manage ChromaDB-backed RAG knowledge bases for LifeHub.

Usage examples:
    python utils/manage_rag.py stats
    python utils/manage_rag.py init --targets nutrition recipe exercise
    python utils/manage_rag.py rebuild --targets all
    python utils/manage_rag.py search --target recipe --query "宫保鸡丁"
"""

from __future__ import annotations

import argparse
import json
import os
import sys
from pathlib import Path
from typing import Any, Callable, Dict, Iterable, List

from dotenv import load_dotenv


PROJECT_ROOT = Path(__file__).resolve().parents[1]
if str(PROJECT_ROOT) not in sys.path:
    sys.path.insert(0, str(PROJECT_ROOT))

load_dotenv(PROJECT_ROOT / ".env")

from app.utils.runtime_env import get_runtime_environment_info  # noqa: E402
from app.services.exercise_rag_service import (  # noqa: E402
    DEFAULT_EXERCISE_DATA_FILE,
    EXERCISE_COLLECTION,
    get_exercise_rag_service,
)
from app.services.nutrition_rag_service import (  # noqa: E402
    DEFAULT_DATA_FILE,
    NUTRITION_COLLECTION,
    get_nutrition_rag_service,
)
from app.services.recipe_graph_service import (  # noqa: E402
    DEFAULT_RECIPE_DATA_FILE,
    RECIPE_GRAPH_COLLECTION,
    get_recipe_graph_service,
)
from app.services.vector_service import DEFAULT_DB_PATH  # noqa: E402


def _target_definitions() -> Dict[str, Dict[str, Any]]:
    return {
        "nutrition": {
            "collection": NUTRITION_COLLECTION,
            "data_file": DEFAULT_DATA_FILE,
            "service_factory": get_nutrition_rag_service,
            "stats": lambda svc: svc.get_knowledge_base_stats(),
            "init": lambda svc: svc.ensure_initialized(),
            "rebuild": lambda svc: svc.rebuild_knowledge_base(),
            "search": lambda svc, query, top_k: svc.search_nutrition(query, top_k=top_k),
        },
        "recipe": {
            "collection": RECIPE_GRAPH_COLLECTION,
            "data_file": DEFAULT_RECIPE_DATA_FILE,
            "service_factory": get_recipe_graph_service,
            "stats": lambda svc: svc.get_knowledge_base_stats(),
            "init": lambda svc: svc.ensure_initialized(),
            "rebuild": lambda svc: svc.rebuild_knowledge_base(),
            "search": lambda svc, query, top_k: svc.search_recipe(query, top_k=top_k),
        },
        "exercise": {
            "collection": EXERCISE_COLLECTION,
            "data_file": DEFAULT_EXERCISE_DATA_FILE,
            "service_factory": get_exercise_rag_service,
            "stats": lambda svc: svc.get_knowledge_base_stats(),
            "init": lambda svc: svc.ensure_initialized(),
            "rebuild": lambda svc: svc.rebuild_knowledge_base(),
            "search": lambda svc, query, top_k: svc.search_exercise(query, top_k=top_k),
        },
    }


TARGETS = _target_definitions()


def _expand_targets(selected: Iterable[str]) -> List[str]:
    selected = list(selected)
    if "all" in selected:
        return list(TARGETS.keys())
    unknown = [target for target in selected if target not in TARGETS]
    if unknown:
        raise ValueError(f"Unknown targets: {', '.join(unknown)}")
    return selected


def _json_dump(payload: Any) -> None:
    print(json.dumps(payload, ensure_ascii=False, indent=2))


def _collect_stats(target_names: Iterable[str]) -> Dict[str, Any]:
    payload: Dict[str, Any] = {
        "chroma_db_path": DEFAULT_DB_PATH,
        "runtime_env": get_runtime_environment_info(),
        "targets": {},
    }
    for target_name in target_names:
        target = TARGETS[target_name]
        service = target["service_factory"]()
        stats = target["stats"](service)
        payload["targets"][target_name] = {
            "collection": target["collection"],
            "data_file": target["data_file"],
            "stats": stats,
        }
    return payload


def command_stats(args: argparse.Namespace) -> int:
    _json_dump(_collect_stats(_expand_targets(args.targets)))
    return 0


def command_init(args: argparse.Namespace) -> int:
    results = {}
    for target_name in _expand_targets(args.targets):
        target = TARGETS[target_name]
        service = target["service_factory"]()
        initialized = bool(target["init"](service))
        results[target_name] = {
            "initialized": initialized,
            "collection": target["collection"],
            "stats": target["stats"](service),
        }
    _json_dump({"action": "init", "results": results})
    return 0


def command_rebuild(args: argparse.Namespace) -> int:
    results = {}
    for target_name in _expand_targets(args.targets):
        target = TARGETS[target_name]
        service = target["service_factory"]()
        row_count = int(target["rebuild"](service))
        results[target_name] = {
            "row_count": row_count,
            "collection": target["collection"],
            "stats": target["stats"](service),
        }
    _json_dump({"action": "rebuild", "results": results})
    return 0


def command_search(args: argparse.Namespace) -> int:
    if not args.query or not args.query.strip():
        raise ValueError("--query is required for search")

    target_name = args.target
    target = TARGETS[target_name]
    service = target["service_factory"]()
    results = target["search"](service, args.query.strip(), args.top_k)
    _json_dump(
        {
            "action": "search",
            "target": target_name,
            "collection": target["collection"],
            "query": args.query.strip(),
            "top_k": args.top_k,
            "results": results,
        }
    )
    return 0


def build_parser() -> argparse.ArgumentParser:
    parser = argparse.ArgumentParser(description="Manage LifeHub RAG knowledge bases.")
    subparsers = parser.add_subparsers(dest="command", required=True)

    parser_stats = subparsers.add_parser("stats", help="Show ChromaDB and collection stats.")
    parser_stats.add_argument(
        "--targets",
        nargs="+",
        default=["all"],
        choices=["all", *TARGETS.keys()],
        help="RAG targets to inspect.",
    )
    parser_stats.set_defaults(func=command_stats)

    parser_init = subparsers.add_parser("init", help="Initialize selected knowledge bases.")
    parser_init.add_argument(
        "--targets",
        nargs="+",
        default=["all"],
        choices=["all", *TARGETS.keys()],
        help="RAG targets to initialize.",
    )
    parser_init.set_defaults(func=command_init)

    parser_rebuild = subparsers.add_parser("rebuild", help="Force rebuild selected knowledge bases.")
    parser_rebuild.add_argument(
        "--targets",
        nargs="+",
        default=["all"],
        choices=["all", *TARGETS.keys()],
        help="RAG targets to rebuild.",
    )
    parser_rebuild.set_defaults(func=command_rebuild)

    parser_search = subparsers.add_parser("search", help="Run a search against one RAG collection.")
    parser_search.add_argument(
        "--target",
        required=True,
        choices=list(TARGETS.keys()),
        help="RAG target to query.",
    )
    parser_search.add_argument("--query", required=True, help="Search query text.")
    parser_search.add_argument("--top-k", type=int, default=3, help="Number of results to return.")
    parser_search.set_defaults(func=command_search)

    return parser


def main() -> int:
    parser = build_parser()
    args = parser.parse_args()
    return int(args.func(args))


if __name__ == "__main__":
    raise SystemExit(main())
