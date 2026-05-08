"""
Runtime environment helpers for keeping LifeHub caches on D:.
"""

from __future__ import annotations

import os
from pathlib import Path
from typing import Dict


DEFAULT_RUNTIME_ROOT = Path(r"D:\LifeHubRuntime")


def _set_env(name: str, value: Path | str) -> str:
    resolved = str(value)
    os.environ[name] = resolved
    return resolved


def configure_runtime_environment() -> Dict[str, str]:
    """
    Force project runtime caches and user-home-derived paths onto D:.

    This must run before importing libraries such as chromadb or
    sentence-transformers because they snapshot environment variables
    and user home paths during import.
    """

    runtime_root = Path(os.getenv("LIFEHUB_RUNTIME_ROOT", str(DEFAULT_RUNTIME_ROOT)))
    cache_home = Path(os.getenv("LIFEHUB_CACHE_HOME", str(runtime_root / "cache")))
    home_dir = Path(os.getenv("LIFEHUB_HOME_DIR", str(runtime_root / "home")))
    hf_home = Path(os.getenv("HF_HOME", str(cache_home / "huggingface")))
    hf_hub_cache = Path(
        os.getenv(
            "HF_HUB_CACHE",
            os.getenv("HUGGINGFACE_HUB_CACHE", str(hf_home / "hub")),
        )
    )
    hf_assets_cache = Path(os.getenv("HF_ASSETS_CACHE", str(hf_home / "assets")))
    hf_modules_cache = Path(os.getenv("HF_MODULES_CACHE", str(hf_home / "modules")))
    sentence_transformers_home = Path(
        os.getenv("SENTENCE_TRANSFORMERS_HOME", str(cache_home / "sentence-transformers"))
    )
    torch_home = Path(os.getenv("TORCH_HOME", str(cache_home / "torch")))
    home_path = str(home_dir)
    if home_dir.drive and home_path.startswith(home_dir.drive):
        home_path = home_path[len(home_dir.drive) :]
    if not home_path.startswith("\\"):
        stripped_home_path = home_path.lstrip("\\/")
        home_path = f"\\{stripped_home_path}"

    managed_dirs = [
        runtime_root,
        cache_home,
        home_dir,
        hf_home,
        hf_hub_cache,
        hf_assets_cache,
        hf_modules_cache,
        sentence_transformers_home,
        torch_home,
    ]
    for directory in managed_dirs:
        directory.mkdir(parents=True, exist_ok=True)

    env_map = {
        "LIFEHUB_RUNTIME_ROOT": _set_env("LIFEHUB_RUNTIME_ROOT", runtime_root),
        "LIFEHUB_CACHE_HOME": _set_env("LIFEHUB_CACHE_HOME", cache_home),
        "LIFEHUB_HOME_DIR": _set_env("LIFEHUB_HOME_DIR", home_dir),
        "HOME": _set_env("HOME", home_dir),
        "USERPROFILE": _set_env("USERPROFILE", home_dir),
        "HOMEDRIVE": _set_env("HOMEDRIVE", home_dir.drive or "D:"),
        "HOMEPATH": _set_env("HOMEPATH", home_path),
        "XDG_CACHE_HOME": _set_env("XDG_CACHE_HOME", cache_home),
        "HF_HOME": _set_env("HF_HOME", hf_home),
        "HF_HUB_CACHE": _set_env("HF_HUB_CACHE", hf_hub_cache),
        "HUGGINGFACE_HUB_CACHE": _set_env("HUGGINGFACE_HUB_CACHE", hf_hub_cache),
        "TRANSFORMERS_CACHE": _set_env("TRANSFORMERS_CACHE", hf_hub_cache),
        "HF_ASSETS_CACHE": _set_env("HF_ASSETS_CACHE", hf_assets_cache),
        "HF_MODULES_CACHE": _set_env("HF_MODULES_CACHE", hf_modules_cache),
        "SENTENCE_TRANSFORMERS_HOME": _set_env(
            "SENTENCE_TRANSFORMERS_HOME",
            sentence_transformers_home,
        ),
        "TORCH_HOME": _set_env("TORCH_HOME", torch_home),
        # 关闭 Chroma 匿名遥测，避免 telemetry 兼容问题干扰日志
        "ANONYMIZED_TELEMETRY": _set_env(
            "ANONYMIZED_TELEMETRY",
            os.getenv("ANONYMIZED_TELEMETRY", "False"),
        ),
    }
    return env_map


def get_runtime_environment_info() -> Dict[str, str]:
    """
    Return the runtime paths after enforcing the D:-drive policy.
    """

    return dict(configure_runtime_environment())
