/** 日记和笔记的云草稿共用键格式；具体编辑器路由由调用方指定。 */
export function cloudDraftLocation(key: string, routes: { edit: string; create: string }) {
  return key.startsWith('edit.')
    ? { name: routes.edit, params: { id: key.slice(5) } }
    : { name: routes.create, query: { draft: key.slice(4) } }
}
