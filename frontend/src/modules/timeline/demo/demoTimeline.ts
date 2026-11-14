import { diaryReading, eventReading, studyReading } from '../api/timeline.api'
import type { EntryType } from '../types/timeline'
import type { Diary, ImportantEvent, StudyRecord, YearProfile } from '@/shared/types/entities'
import { snapshotTimeline } from './snapshotTimeline'
import riverCover from './river.svg'
import studioCover from './studio.svg'

const stamp = { createdAt: '2025-06-12T08:00:00Z', updatedAt: '2025-06-12T08:00:00Z' }
const personal = { ...stamp, stageId: null, tagNames: [] }
const diaries: Diary[] = [
  { ...personal, id: '1', recordDate: '2021-09-04', title: '沿着河走回家',
    content: '搬来这座城的第一周，我还没认全街名。傍晚，我绕过车站，一直沿河走。水面有一道很长的光，风里有一点桂花味。回家后我在纸上画了一张歪歪扭扭的地图，把那条安静的路圈了起来。',
    mediaIds: ['river'], tagNames: ['新城市'] },
  { ...personal, id: '2', recordDate: '2023-04-16', title: '桌上的第一只杯子',
    content: '杯口不太圆，把手也有一点斜。我还是把它放在桌上，用它喝早上的第一杯水。原来做一件事，可以只是因为喜欢。',
    mediaIds: ['studio'] },
  { ...personal, id: '3', recordDate: '2025-06-12', title: '晚饭之后的散步',
    content: '从前总觉得要走得快一点。今天下过雨，路灯把叶子照得发亮，我慢慢走完了这段熟悉的路。',
    mediaIds: [] },
]
const studyRecords: StudyRecord[] = [
  { ...personal, id: '1', studyDate: '2023-04-16', title: '在陶泥里练习慢下来', content: '学着在转盘上给陶泥定中心。试了几次，手一紧，泥就偏了。', understanding: '手稳住，泥才会自己回到中间。', questions: '下一次试试更慢的转速。', noteId: null, noteTitleSnapshot: null },
  { ...personal, id: '2', studyDate: '2025-06-12', title: '给旧照片写一句话', content: '试着用一句具体的话替代“那天很开心”。写下人、地点，以及记得的一样东西。', understanding: '一杯凉掉的茶，也可以是记忆的入口。', questions: null, noteId: null, noteTitleSnapshot: null },
]
const events: ImportantEvent[] = [
  { ...personal, id: '1', eventDate: '2021-09-04', title: '在新城市安顿下来', description: '把最后一箱书摆上架，第一次在新家做了晚饭。', diaryId: '1', mediaIds: [] },
  { ...personal, id: '2', eventDate: '2025-06-12', title: '把散落的回忆整理成册', description: '从一张旧车票开始，为这些年写下几段回顾。', diaryId: null, mediaIds: [] },
]
const profiles: YearProfile[] = [
  { ...stamp, id: '1', year: 2021, title: '搬到有河的城市', summary: '在陌生的街巷里，慢慢认出了回家的路。', coverMediaId: 'river' },
  { ...stamp, id: '2', year: 2023, title: '开始把周末留给自己', summary: '学做陶器、逛早市，也重新习惯了一个人度过安静的下午。', coverMediaId: 'studio' },
  { ...stamp, id: '3', year: 2025, title: '日子有了自己的节奏', summary: '把几段走过的路写下来。它们并不宏大，却值得翻阅。', coverMediaId: null },
]

export const demoTimeline = {
  ...snapshotTimeline({ diaries, studyRecords, events, profiles }),
  image(id: string) {
    if (id === 'river') return riverCover
    if (id === 'studio') return studioCover
    return null
  },
  entry(type: EntryType, id: string) {
    if (type === 'diary') {
      const record = diaries.find(r => r.id === id)
      if (record) return diaryReading(record)
    } else if (type === 'study') {
      const record = studyRecords.find(r => r.id === id)
      if (record) return studyReading(record)
    } else {
      const record = events.find(r => r.id === id)
      if (record) return eventReading(record)
    }
    throw new Error('找不到这一页')
  },
}
