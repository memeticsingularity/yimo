import type { AniimoCreature, AniimoList, AniimoMeta, AniimoQuery } from './aniimo'
import type {
  EggMap,
  EggMapFilters,
  EggMapList,
  EggMapMeta,
  EggMapQuery,
  GraphPayload,
  ItemDetail,
  ItemList,
  ItemRequirements,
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
    return request<Meta>('/api/meta')
  },

  items(params: { keyword?: string; category?: string; source?: string; limit?: number }): Promise<ItemList> {
    return request<ItemList>(`/api/items${query(params)}`)
  },

  item(id: string): Promise<ItemDetail> {
    return request<ItemDetail>(`/api/items/${encodeURIComponent(id)}`)
  },

  plan(body: PlanRequest): Promise<PlanResult> {
    return request<PlanResult>('/api/craft/plan', {
      method: 'POST',
      body: JSON.stringify(body),
    })
  },

  requirements(id: string): Promise<ItemRequirements> {
    return request<ItemRequirements>(`/api/items/${encodeURIComponent(id)}/requirements`)
  },

  station(id: string): Promise<StationDetail> {
    return request<StationDetail>(`/api/stations/${encodeURIComponent(id)}`)
  },

  stations(): Promise<StationDetail[]> {
    return request<StationDetail[]>('/api/stations')
  },

  eggMapsMeta(): Promise<EggMapMeta> {
    return request<EggMapMeta>('/api/egg-maps/meta')
  },

  eggMaps(params: EggMapQuery = {}): Promise<EggMapList> {
    return request<EggMapList>(`/api/egg-maps${query({
      scope: params.scope,
      gate: params.gate,
      difficulty: params.difficulty,
      exitCat: params.exitCat,
      exitForm: params.exitForm,
      dungeon: params.dungeon,
      boss: params.boss,
      page: params.page,
      pageSize: params.pageSize,
    })}`)
  },

  eggMap(id: string): Promise<EggMap> {
    return request<EggMap>(`/api/egg-maps/${encodeURIComponent(id)}`)
  },

  aniimoMeta(): Promise<AniimoMeta> {
    return request<AniimoMeta>('/api/creatures/meta')
  },

  aniimoList(params: AniimoQuery = {}): Promise<AniimoList> {
    return request<AniimoList>(`/api/creatures${query({
      keyword: params.keyword,
      album: params.album,
      element: params.element,
      role: params.role,
      stage: params.stage,
      habitat: params.habitat,
      form: params.form,
      home: params.home,
      traversal: params.traversal,
      explore: params.explore,
      sortBy: params.sortBy,
      viewMode: params.viewMode,
      page: params.page,
      pageSize: params.pageSize,
    })}`)
  },

  aniimoCreature(id: string): Promise<AniimoCreature> {
    return request<AniimoCreature>(`/api/creatures/${encodeURIComponent(id)}`)
  },

  eggMapFilters(): Promise<EggMapFilters> {
    return request<EggMapFilters>('/api/settings/egg-map-filters')
  },

  saveEggMapFilters(filters: EggMapFilters): Promise<EggMapFilters> {
    return request<EggMapFilters>('/api/settings/egg-map-filters', {
      method: 'PUT',
      body: JSON.stringify(filters),
    })
  },

  graph(params: { rootId?: string; depth?: number; direction?: 'down' | 'up' | 'both'; limit?: number }): Promise<GraphPayload> {
    return request<GraphPayload>(`/api/graph${query(params)}`)
  },

  reload(): Promise<Meta> {
    return request<Meta>('/api/admin/reload', { method: 'POST' })
  },
}
