export interface AdminRepository {
  id: number
  name: string
  description: string | null
  language: string | null
  pushedAt: string | null
  selected: boolean
}
