# POST /api/admin/reload

重新装载 `backend/data` 下的配方数据，返回最新的 `meta`。改完 JSON 不用重启后端。

## 请求

```http
POST /api/admin/reload
```

无请求体。

## 响应

与 [GET /api/meta](meta.md) 相同。

## 权限

只有 `yimo.allow-reload=true`（`backend/src/main/resources/application.yml`，默认 `true`）时才开放。

## 错误

| 状态码 | 场景 |
| --- | --- |
| 403 | `yimo.allow-reload=false`，返回 ProblemDetail，`detail` 为「已禁用热重载」 |
| 500 | 数据装载失败 |

## 调用方

合成页的「重载数据」按钮（`frontend/src/App.vue`）。
