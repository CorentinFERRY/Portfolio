import axios from 'axios'

import type { ProjectResponse } from '../types/project'

const API_BASE_URL = '/api'

// Longer than the backend's own wait for GitHub (GITHUB_LOAD_TIMEOUT_MS, 15 s
// by default), so that its 503 arrives before the browser gives up.
const PROJECTS_TIMEOUT_MS = 20_000

export class ProjectsUnavailableError extends Error {
  constructor() {
    super('Unable to load projects')
    this.name = 'ProjectsUnavailableError'
  }
}

export async function getProjects(): Promise<ProjectResponse[]> {
  try {
    const response = await axios.get<unknown>(`${API_BASE_URL}/projects`, {
      timeout: PROJECTS_TIMEOUT_MS,
    })

    if (!Array.isArray(response.data)) {
      throw new ProjectsUnavailableError()
    }

    return response.data as ProjectResponse[]
  } catch {
    throw new ProjectsUnavailableError()
  }
}
