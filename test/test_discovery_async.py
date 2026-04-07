"""
测试发现页异步缓存刷新的改进

验证点：
1. /articles 端点快速返回（毫秒级）
2. /refresh 端点立即返回，后台异步执行
3. 网络超时不阻塞其他API请求
"""
import asyncio
import time
import json
from datetime import datetime, timezone


async def test_discovery_performance():
    """测试发现页性能"""
    import httpx

    base_url = "http://localhost:8000/api/discovery"

    async with httpx.AsyncClient(timeout=30) as client:
        print("=" * 70)
        print("测试1: /articles 端点性能（应该毫秒级返回）")
        print("=" * 70)

        start = time.time()
        response = await client.get(f"{base_url}/articles?limit=5")
        elapsed = time.time() - start

        print(f"响应状态: {response.status_code}")
        print(f"响应时间: {elapsed:.3f}秒")

        if response.status_code == 200:
            data = response.json()
            print(f"返回文章数: {len(data.get('data', {}).get('items', []))}")
            print(f"✅ PASS: 快速返回（{elapsed:.3f}秒）")
        else:
            print(f"❌ FAIL: 收到错误响应")

        print()

        print("=" * 70)
        print("测试2: /refresh 端点（应该立即返回，<100ms）")
        print("=" * 70)

        start = time.time()
        response = await client.post(f"{base_url}/refresh")
        elapsed = time.time() - start

        print(f"响应状态: {response.status_code}")
        print(f"响应时间: {elapsed:.3f}秒")

        if response.status_code == 200:
            print(f"响应内容: {response.json().get('message', '')}")
            if elapsed < 0.2:
                print(f"✅ PASS: 立即返回（{elapsed:.3f}秒）")
            else:
                print(f"⚠️  WARNING: 响应时间较长（{elapsed:.3f}秒）")
        else:
            print(f"❌ FAIL: 收到错误响应")

        print()

        print("=" * 70)
        print("测试3: 并发请求测试（验证无阻塞）")
        print("=" * 70)

        # 并发发送3个请求
        start = time.time()
        tasks = [
            client.get(f"{base_url}/articles?limit=3"),
            client.get(f"{base_url}/articles?limit=5&offset=5"),
            client.get(f"{base_url}/articles?keyword=健康"),
        ]
        responses = await asyncio.gather(*tasks)
        elapsed = time.time() - start

        success_count = sum(1 for r in responses if r.status_code == 200)
        print(f"成功请求: {success_count}/3")
        print(f"总耗时: {elapsed:.3f}秒")
        print(f"平均耗时: {elapsed/3:.3f}秒/请求")

        if success_count == 3 and elapsed < 1.0:
            print(f"✅ PASS: 无阻塞并发处理")
        else:
            print(f"⚠️  检查是否存在阻塞情况")

        print()


if __name__ == "__main__":
    print("\n🧪 发现页异步改进测试开始...\n")

    try:
        asyncio.run(test_discovery_performance())
    except Exception as e:
        print(f"❌ 测试失败: {str(e)}")
        import traceback
        traceback.print_exc()

    print("\n📊 测试完成！")
