import type { RouteRecordRaw } from 'vue-router'
import MainLayout from '@/layouts/MainLayout.vue'
import ManageLayout from '@/layouts/ManageLayout.vue'

export const routes: RouteRecordRaw[] = [
  {
    path: '/privacy',
    name: 'data-privacy',
    component: () => import('@/modules/data-management/DataPrivacyView.vue'),
    meta: { title: '隐私与数据', public: true },
  },
  {
    path: '/recover-password',
    name: 'recover-password',
    component: () => import('@/modules/auth/views/RecoverPasswordView.vue'),
    meta: { title: '找回密码' },
  },
  {
    path: '/login',
    name: 'login',
    component: () => import('@/modules/auth/views/LoginView.vue'),
    meta: { title: '登录' },
  },
  {
    path: '/register',
    name: 'register',
    component: () => import('@/modules/auth/views/RegisterView.vue'),
    meta: { title: '注册' },
  },
  {
    path: '/',
    redirect: '/timeline',
  },
  {
    path: '/timeline',
    component: MainLayout,
    children: [
      { path: '', name: 'timeline', component: () => import('@/modules/timeline/views/JourneyView.vue'), meta: { title: '岁月长卷', depth: 1 } },
      { path: 'year/:year', name: 'timeline-year', component: () => import('@/modules/timeline/views/JourneyView.vue'), meta: { title: '年度章节', depth: 2 } },
      { path: 'year/:year/month/:month', name: 'timeline-month', component: () => import('@/modules/timeline/views/JourneyView.vue'), meta: { title: '月度序言', depth: 3 } },
      { path: 'day/:date', name: 'timeline-day', component: () => import('@/modules/timeline/views/DayDetailView.vue'), meta: { title: '正文书页', depth: 4, dayWorkspace: true } },
      { path: 'day/:date/:type/:id', name: 'timeline-entry', component: () => import('@/modules/timeline/views/EntryReadingView.vue'), meta: { title: '阅读记录', depth: 5 } },
    ],
  },
  {
    path: '/account',
    component: MainLayout,
    children: [
      { path: 'settings', name: 'account-settings', component: () => import('@/modules/settings/views/SettingsView.vue'), meta: { title: '年鉴装帧与个人设置' } },
    ],
  },
  {
    path: '/search',
    component: MainLayout,
    children: [
      {
        path: '',
        name: 'search',
        component: () => import('@/modules/search/views/SearchView.vue'),
        meta: { title: '搜索' },
      },
    ],
  },
  // ---- 管理中心 ----
  {
    path: '/manage',
    component: ManageLayout,
    redirect: '/manage/library',
    children: [
      { path: 'library', component: () => import('@/modules/library/RecordLibrary.vue'), children: [
        { path: '', name:'library', component: () => import('@/modules/library/LibraryReader.vue') },
        { path: 'diary/new', name:'library-new', component: () => import('@/modules/diary/views/DiaryEditorView.vue') },
        { path: 'diary/:id/edit', name:'library-edit', component: () => import('@/modules/diary/views/DiaryEditorView.vue') },
      ], meta: {title:'记录库'} },
      { path: 'deleted-records', name: 'manage-trash', component: () => import('@/modules/trash/views/DeletedRecordsView.vue'), meta: { title: '最近删除' } },
      { path: 'diaries', name: 'manage-diaries', component: () => import('@/modules/diary/views/DiaryListView.vue'), meta: { title: '查找日记' } },
      { path: 'diary-drafts', name: 'diary-drafts', component: () => import('@/modules/diary/views/DiaryDraftListView.vue'), meta: { title: '日记云草稿' } },
      { path: 'diaries/new', name: 'manage-diary-new', component: () => import('@/modules/diary/views/DiaryEditorView.vue'), meta: { title: '新建日记' } },
      { path: 'diaries/:id/edit', name: 'manage-diary-edit', component: () => import('@/modules/diary/views/DiaryEditorView.vue'), meta: { title: '编辑日记' } },
      { path: 'knowledge', redirect: '/manage/knowledge/notes', meta: { title: '知识库' } },
      { path: 'knowledge/categories', name: 'manage-categories', component: () => import('@/modules/knowledge/views/KnowledgeCategoriesView.vue'), meta: { title: '知识分类' } },
      { path: 'knowledge/notes', name: 'manage-notes', component: () => import('@/modules/knowledge/views/KnowledgeNotesView.vue'), meta: { title: '知识笔记' } },
      { path: 'knowledge/note-drafts', name: 'note-drafts', component: () => import('@/modules/knowledge/views/KnowledgeNoteDraftListView.vue'), meta: { title: '笔记云草稿' } },
      { path: 'knowledge/notes/new', name: 'manage-note-new', component: () => import('@/modules/knowledge/views/KnowledgeNoteEditorView.vue'), meta: { title: '新建笔记' } },
      { path: 'knowledge/notes/:id(\\d+)', name: 'manage-note-read', component: () => import('@/modules/knowledge/views/KnowledgeNoteReadingView.vue'), meta: { title: '阅读笔记' } },
      { path: 'knowledge/notes/:id/edit', name: 'manage-note-edit', component: () => import('@/modules/knowledge/views/KnowledgeNoteEditorView.vue'), meta: { title: '编辑笔记' } },
      { path: 'study-records', name: 'manage-study', component: () => import('@/modules/study/views/StudyRecordListView.vue'), meta: { title: '学习记录' } },
      { path: 'stages', name: 'manage-stages', component: () => import('@/modules/life-stage/views/LifeStageListView.vue'), meta: { title: '人生篇章' } },
      { path: 'events', name: 'manage-events', component: () => import('@/modules/event/views/EventListView.vue'), meta: { title: '重要事件' } },
      { path: 'albums', name: 'manage-albums', component: () => import('@/modules/media/views/AlbumView.vue'), meta: { title: '相册' } },
      { path: 'months', name: 'manage-months', component: () => import('@/modules/timeline/views/MonthProfilesView.vue'), meta: { title: '月度回顾' } },
      { path: 'years', name: 'manage-years', component: () => import('@/modules/timeline/views/YearProfilesView.vue'), meta: { title: '年度回顾' } },
      { path: 'data', name: 'manage-data', redirect: { name: 'account-settings', query: { dialog: 'export' } } },
      { path: 'settings', name: 'manage-settings', redirect: { name: 'account-settings' } },
    ],
  },
  { path: '/:pathMatch(.*)*', redirect: { path: '/timeline', query: {}, hash: '' } },
]
