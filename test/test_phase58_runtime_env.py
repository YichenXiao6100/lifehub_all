"""
Phase 58 tests: runtime cache placement should stay on D:-backed paths.
"""

from pathlib import Path

from app.utils.runtime_env import configure_runtime_environment


def test_runtime_environment_forces_project_caches_off_c_drive(monkeypatch, tmp_path):
    runtime_root = tmp_path / "runtime-root"

    monkeypatch.setenv("LIFEHUB_RUNTIME_ROOT", str(runtime_root))
    monkeypatch.delenv("LIFEHUB_CACHE_HOME", raising=False)
    monkeypatch.delenv("LIFEHUB_HOME_DIR", raising=False)
    monkeypatch.delenv("HF_HOME", raising=False)
    monkeypatch.delenv("HF_HUB_CACHE", raising=False)
    monkeypatch.delenv("HUGGINGFACE_HUB_CACHE", raising=False)
    monkeypatch.delenv("TRANSFORMERS_CACHE", raising=False)
    monkeypatch.delenv("HF_ASSETS_CACHE", raising=False)
    monkeypatch.delenv("HF_MODULES_CACHE", raising=False)
    monkeypatch.delenv("SENTENCE_TRANSFORMERS_HOME", raising=False)
    monkeypatch.delenv("TORCH_HOME", raising=False)
    monkeypatch.setenv("USERPROFILE", r"C:\Users\wxt")
    monkeypatch.setenv("HOME", r"C:\Users\wxt")

    env_map = configure_runtime_environment()

    assert env_map["USERPROFILE"] == str(runtime_root / "home")
    assert env_map["HOME"] == str(runtime_root / "home")
    assert env_map["XDG_CACHE_HOME"] == str(runtime_root / "cache")
    assert env_map["HF_HOME"] == str(runtime_root / "cache" / "huggingface")
    assert env_map["HF_HUB_CACHE"] == str(runtime_root / "cache" / "huggingface" / "hub")
    assert env_map["SENTENCE_TRANSFORMERS_HOME"] == str(runtime_root / "cache" / "sentence-transformers")
    assert Path(env_map["HF_HOME"]).is_dir()
    assert Path(env_map["SENTENCE_TRANSFORMERS_HOME"]).is_dir()
