/**
 * Mock 内存数据库：所有模拟接口共享同一份数据，行为尽量贴近后端语义。
 * 不是正式业务库——仅供 VITE_USE_MOCK=true 时使用（见 DEV-NOTES §3）。
 */
import type {
  Diary, ImportantEvent, KnowledgeCategory, KnowledgeNote, LifeStage,
  MediaFile, StudyRecord, User, YearProfile,
} from '@/shared/types/entities'

export interface MockDb {
  users: User[]
  userPasswords: Record<string, string>
  stages: LifeStage[]
  yearProfiles: YearProfile[]
  diaries: Diary[]
  categories: KnowledgeCategory[]
  notes: KnowledgeNote[]
  records: StudyRecord[]
  events: ImportantEvent[]
  medias: MediaFile[]
}

let seq = 1000
export function nextId(): string {
  seq += 1
  return String(seq)
}

export const mockDb: MockDb = {
  users: [],
  userPasswords: {},
  stages: [],
  yearProfiles: [],
  diaries: [],
  categories: [],
  notes: [],
  records: [],
  events: [],
  medias: [],
}
