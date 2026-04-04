# LifeHub RAG Runtime and ChromaDB Guide

This document is the runtime guide for the backend RAG stack.

## What is actually wired into service logic

- Nutrition RAG:
  - Service: `app/services/nutrition_rag_service.py`
  - Real entry: `FoodAIService.analyze_food_nutrition()`
  - API path: `/api/food/analyze`
- Recipe/allergen RAG:
  - Service: `app/services/recipe_graph_service.py`
  - Real entry: `food_service.check_allergens()`
  - API path: `/api/food/allergen/check`
  - Current behavior: `food_service` now calls `allergen_service.check_allergens_with_rag()`
- Exercise/METs RAG:
  - Service: `app/services/exercise_rag_service.py`
  - Real entries: `trip_service` and `weather_service`
  - Current behavior: both now use `get_mets_service()` so the singleton carries injected exercise RAG

## Where ChromaDB is stored

- Persistent path: `lifehub-backend/data/chroma_db`
- Backend wrapper: `app/services/vector_service.py`
- Client mode: embedded Chroma with `chromadb.PersistentClient`
- Telemetry: disabled for the project client

This backend does not need a separate Chroma server process.

## Where model and cache files are stored

All project runtime caches are forced onto `D:`:

- Runtime root: `D:\LifeHubRuntime`
- Runtime cache root: `D:\LifeHubRuntime\cache`
- Hugging Face cache: `D:\LifeHubRuntime\cache\huggingface`
- Sentence Transformers cache: `D:\LifeHubRuntime\cache\sentence-transformers`
- Torch cache: `D:\LifeHubRuntime\cache\torch`
- Process home used by Chroma telemetry paths: `D:\LifeHubRuntime\home`

The enforcement points are:

- `app/utils/runtime_env.py`
- `app/main.py`
- `app/services/embedding_service.py`
- `app/services/vector_service.py`
- `utils/manage_rag.py`
- `start_lifehub.ps1`

This is intentional so the D-drive policy still holds even if the backend is started outside the usual batch script.

## Manage RAG collections

Run commands inside `lifehub-backend` with the `software_contest` environment.

### Show stats

```powershell
python utils/manage_rag.py stats
```

This prints:

- ChromaDB path
- Effective runtime cache paths
- Per-collection row counts
- Initialization state

### Initialize all knowledge bases

```powershell
python utils/manage_rag.py init --targets all
```

### Rebuild all knowledge bases

```powershell
python utils/manage_rag.py rebuild --targets all
```

### Run retrieval checks

```powershell
python utils/manage_rag.py search --target nutrition --query "番茄炒蛋"
python utils/manage_rag.py search --target recipe --query "宫保鸡丁"
python utils/manage_rag.py search --target exercise --query "拳击训练"
```

## Expected collections

- Nutrition: `nutrition_knowledge`
- Recipe graph: `recipe_knowledge_graph`
- Exercise: `exercise_knowledge`

## Recommended verification path

1. Initialize or inspect the collections with `manage_rag.py`.
2. Verify raw retrieval with the three `search` commands above.
3. Verify the real API/service entry points:
   - `POST /api/food/allergen/check`
   - `POST /api/food/analyze`
   - `METsService.get_exercise_info("拳击训练")` or trip/weather logic using the shared singleton

## What was fixed in this round

- `food_service` no longer stops at the legacy keyword-only allergen path.
- `trip_service` no longer creates a standalone `METsService()` without RAG injection.
- `weather_service` no longer creates a standalone `METsService()` without RAG injection.
- Runtime cache placement is now enforced in code, not just by manual shell commands.
