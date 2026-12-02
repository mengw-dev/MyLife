import { post } from '@/shared/api/http'
import { mockApiEnabled } from '@/shared/api/config'

export const accountArchiveAvailable = !mockApiEnabled

export type ExportFormat = 'markdown' | 'json'
export type ExportSection = 'diaries' | 'studyRecords' | 'events' | 'yearProfiles' | 'knowledge' | 'stages'

export interface ExportRequest {
  format: ExportFormat
  include: ExportSection[]
  from?: string
  to?: string
  categoryId?: string
}

/** Mock 环境下返回的可下载文件元信息（content 为文本内容） */
export interface MockExportFile {
  fileName: string
  sizeBytes: number
  content: string
}

export interface ExportDownloadMetadata {
  fileName: string
  sizeBytes: number
}

const contentTypeOf: Record<ExportFormat, string> = {
  markdown: 'text/markdown',
  json: 'application/json',
}

/** 触发浏览器下载（真实 blob 与 Mock 转出的 blob 共用） */
function downloadBlob(blob: Blob, fileName: string): void {
  const url = URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = fileName
  document.body.appendChild(link)
  link.click()
  document.body.removeChild(link)
  URL.revokeObjectURL(url)
}

export const dataApi = {
  async downloadAccountArchive(): Promise<void> {
    const archive = await post<Blob>('/exports/archive', {}, { responseType: 'blob' })
    downloadBlob(archive, 'mylife-archive.zip')
  },
  /** 普通导出 */
  async exportFile(payload: ExportRequest): Promise<ExportDownloadMetadata> {
    if (mockApiEnabled) {
      const data = await post<MockExportFile>('/exports', payload)
      downloadBlob(new Blob([data.content], { type: contentTypeOf[payload.format] }), data.fileName)
      return { fileName: data.fileName, sizeBytes: data.sizeBytes }
    }
    const blob = await post<Blob>('/exports', payload, { responseType: 'blob' })
    const fileName = `myLife-export.${payload.format === 'markdown' ? 'md' : payload.format}`
    downloadBlob(blob, fileName)
    return { fileName, sizeBytes: blob.size }
  },
}
