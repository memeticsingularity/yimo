import type { AniimoAtlas, AniimoCreature } from './aniimo'
import type {
  EggMapData,
  GraphPayload,
  ItemDetail,
  ItemList,
  ItemRequirements,
  LocalConfig,
  Meta,
  PlanRequest,
  PlanResult,
  StationDetail,
} from './types'

/** 生产环境可以把 VITE_API_BASE 指向后端域名；开发期留空，走 vite proxy。 */
const BASE: string = (import.meta.env.VITE_API_BASE as string | undefined) ?? ''

export class ApiError extends Error {
  readonly status: number

  constructor(message: string, status: number) {
    super(message)
    this.name = 'ApiError'
    this.status = status
  }
}

async function request<T>(path: string, init?: RequestInit): Promise<T> {
  let response: Response
  try {
    response = await fetch(`${BASE}${path}`, {
      headers: { 'Content-Type': 'application/json' },
      ...init,
    })
  } catch (cause) {
    throw new ApiError(`连不上后端（${(cause as Error).message}）`, 0)
  }
  if (!response.ok) {
    let message = `请求失败（HTTP ${response.status}）`
    try {
      const problem = (await response.json()) as { detail?: string; title?: string }
      message = problem.detail ?? problem.title ?? message
    } catch {
      // 错误体不是 JSON，保留默认文案
    }
    throw new ApiError(message, response.status)
  }
  return (await response.json()) as T
}

function query(params: Record<string, string | number | undefined>): string {
  const search = new URLSearchParams()
  for (const [key, value] of Object.entries(params)) {
    if (value !== undefined && value !== '') {
      search.set(key, String(value))
    }
  }
  const text = search.toString()
  return text ? `?${text}` : ''
}

export const api = {
  meta(): Promise<Meta> {
    return request<Meta>('/api/v1/meta')
  },

  items(params: { keyword?: string; category?: string; source?: string; limit?: number }): Promise<ItemList> {
    return request<ItemList>(`/api/v1/items${query(params)}`)
  },

  item(id: string): Promise<ItemDetail> {
    return request<ItemDetail>(`/api/v1/items/${encodeURIComponent(id)}`)
  },

  plan(body: PlanRequest): Promise<PlanResult> {
    return request<PlanResult>('/api/v1/craft/plan', {
      method: 'POST',
      body: JSON.stringify(body),
    })
  },

  requirements(id: string): Promise<ItemRequirements> {
    return request<ItemRequirements>(`/api/v1/items/${encodeURIComponent(id)}/requirements`)
  },

  station(id: string): Promise<StationDetail> {
    return request<StationDetail>(`/api/v1/stations/${encodeURIComponent(id)}`)
  },

  stations(): Promise<StationDetail[]> {
    return request<StationDetail[]>('/api/v1/stations')
  },

  eggMaps(): Promise<EggMapData> {
    return request<EggMapData>('/api/v1/egg-maps')
  },

  aniimo(): Promise<AniimoAtlas> {
    return request<AniimoAtlas>('/api/v1/aniimo')
  },

  aniimoCreature(id: string): Promise<AniimoCreature> {
    return request<AniimoCreature>(`/api/v1/aniimo/${encodeURIComponent(id)}`)
  },

  localConfig(): Promise<LocalConfig> {
    return request<LocalConfig>('/api/v1/local-config')
  },

  patchLocalConfig(patch: LocalConfig): Promise<LocalConfig> {
    return request<LocalConfig>('/api/v1/local-config', {
      method: 'PATCH',
      body: JSON.stringify(patch),
    })
  },

  graph(params: { rootId?: string; depth?: number; direction?: 'down' | 'up' | 'both'; limit?: number }): Promise<GraphPayload> {
    return request<GraphPayload>(`/api/v1/graph${query(params)}`)
  },

  reload(): Promise<Meta> {
    return request<Meta>('/api/v1/admin/reload', { method: 'POST' })
  },
}
