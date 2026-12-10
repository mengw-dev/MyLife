/**
 * Mock 内存数据库：所有模拟接口共享同一份数据，行为尽量贴近后端语义。
 * 不是正式业务库——仅供 VITE_USE_MOCK=true 时使用（见 DEV-NOTES §3）。
 */
import type {
  Diary, ImportantEvent, KnowledgeCategory, KnowledgeNote, LifeStage,
  MediaFile, StudyRecord, User, YearProfile,
} from '@/shared/types/entities'
import type { MonthProfile } from '@/modules/timeline/types/timeline'

interface MockRecords {
  stages: LifeStage[]
  yearProfiles: YearProfile[]
  monthProfiles: (MonthProfile & { userId: string })[]
  reviewVersions: Map<string, number>
  diaryCreationReceipts: Map<string, { diaryId: string; requestHash: string }>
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

/** 全局唯一 Mock 库实例：所有模块的 mock 处理器共享同一份数据 */
export const mockUsers: User[] = []
export const mockPasswords = new Map<string, string>()

function emptyRecords(): MockRecords {
  return {
    stages: [], yearProfiles: [], monthProfiles: [], reviewVersions: new Map(),
    diaryCreationReceipts: new Map(),
    diaries: [], categories: [], notes: [], records: [], events: [], medias: [],
  }
}

const accountRecords = new Map<string, MockRecords>()
export let mockDb = emptyRecords()

export function selectMockRecords(userId: string | null) {
  mockDb = userId ? accountRecords.get(userId) ?? emptyRecords() : emptyRecords()
  if (userId) accountRecords.set(userId, mockDb)
}

export function deleteMockAccount(userId: string) {
  const index = mockUsers.findIndex(user => user.id === userId)
  if (index >= 0) mockUsers.splice(index, 1)
  mockPasswords.delete(userId)
  accountRecords.delete(userId)
}
