/*
 * Licensed to the Apache Software Foundation (ASF) under one or more
 * contributor license agreements. See the NOTICE file distributed with
 * this work for additional information regarding copyright ownership.
 * The ASF licenses this file to You under the Apache License, Version 2.0
 * (the "License"); you may not use this file except in compliance with
 * the License. You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

const LOCALE_STORAGE_KEY = 'mcf_ui_locale';

const ACCEPT_LANGUAGES = {
  en: 'en-US,en;q=0.9',
  es: 'es-ES,es;q=0.9,en;q=0.5',
  ja: 'ja-JP,ja;q=0.9,en;q=0.5',
  zh: 'zh-CN,zh;q=0.9,en;q=0.5',
};

const DICTIONARIES = {
  en: {
    'brand.sub': 'Admin Console • API v2',
    'nav.overview': 'Overview',
    'nav.group.outputs': 'Outputs',
    'nav.transformations': 'Transformation Connections',
    'nav.outputs': 'Output Connections',
    'nav.group.authorities': 'Authorities',
    'nav.authorityGroups': 'Authority Groups',
    'nav.mappings': 'User Mappings',
    'nav.authorities': 'Authority Connections',
    'nav.group.repositories': 'Repositories',
    'nav.repositories': 'Repository Connections',
    'nav.notifications': 'Notification Connections',
    'nav.group.jobs': 'Jobs',
    'nav.jobs': 'List All Jobs',
    'nav.jobStatuses': 'Status & Job Management',
    'nav.group.statusReports': 'Status Reports',
    'nav.reportDocument': 'Document Status',
    'nav.reportQueue': 'Queue Status',
    'nav.group.historyReports': 'History Reports',
    'nav.reportSimple': 'Simple History',
    'nav.reportMaxActivity': 'Maximum Activity',
    'nav.reportMaxBandwidth': 'Maximum Bandwidth',
    'nav.reportResult': 'Result Histogram',
    'nav.group.gitops': 'GitOps',
    'nav.config': 'Configuration-as-Code',
    'topbar.quickJump': 'Quick Jump',
    'topbar.activityTail': 'Activity Tail',
    'topbar.signIn': 'Sign In',
    'topbar.signOut': 'Sign Out',
    'hero.eyebrow': 'Apache ManifoldCF • Spring Boot 4.2',
    'hero.heading': 'Crawler Control Plane',
    'hero.sub': 'Manage connectors, multi-stage pipelines, crawl jobs, status & history reports, and declarative GitOps manifests in one place.',
    'hero.manageJobs': '+ Manage Jobs',
    'hero.liveStatus': 'Live Status',
    'hero.gitops': 'GitOps YAML',
    'dashboard.runtimeTitle': 'Runtime & API Status',
    'dashboard.heapLabel': 'JVM Heap Usage',
    'dashboard.recentJobs': 'Recent Crawl Jobs',
    'dashboard.viewAll': 'View All →',
    'toolbar.refresh': 'Refresh',
    'toolbar.create': '+ Create New',
    'toolbar.testAll': 'Test All Status',
    'toolbar.searchPlaceholder': 'Filter table rows...',
    'toolbar.autoRefresh': 'Auto-refresh (5s)',
    'report.run': 'Run Report',
    'report.exportCsv': 'Export CSV',
    'report.exportJson': 'Export JSON',
    'report.errorsOnly': 'Errors Only',
    'report.toggleChart': 'Show Chart',
    'config.load': 'Load Current Topology',
    'config.download': 'Download',
    'config.copy': 'Copy',
    'config.dryRun': 'Dry-Run Import',
    'config.apply': 'Apply Import',
  },
  es: {
    'brand.sub': 'Consola de Administración • API v2',
    'nav.overview': 'Resumen',
    'nav.group.outputs': 'Salidas',
    'nav.transformations': 'Conexiones de Transformación',
    'nav.outputs': 'Conexiones de Salida',
    'nav.group.authorities': 'Autoridades',
    'nav.authorityGroups': 'Grupos de Autoridad',
    'nav.mappings': 'Mapeos de Usuario',
    'nav.authorities': 'Conexiones de Autoridad',
    'nav.group.repositories': 'Repositorios',
    'nav.repositories': 'Conexiones de Repositorio',
    'nav.notifications': 'Conexiones de Notificación',
    'nav.group.jobs': 'Trabajos',
    'nav.jobs': 'Listar Trabajos',
    'nav.jobStatuses': 'Estado y Gestión de Trabajos',
    'nav.group.statusReports': 'Informes de Estado',
    'nav.reportDocument': 'Estado de Documentos',
    'nav.reportQueue': 'Estado de Cola',
    'nav.group.historyReports': 'Informes de Historial',
    'nav.reportSimple': 'Historial Simple',
    'nav.reportMaxActivity': 'Actividad Máxima',
    'nav.reportMaxBandwidth': 'Ancho de Banda Máximo',
    'nav.reportResult': 'Histograma de Resultados',
    'nav.group.gitops': 'GitOps',
    'nav.config': 'Configuración como Código',
    'topbar.quickJump': 'Ir rápido',
    'topbar.activityTail': 'Actividad en vivo',
    'topbar.signIn': 'Iniciar sesión',
    'topbar.signOut': 'Cerrar sesión',
    'hero.eyebrow': 'Apache ManifoldCF • Spring Boot 4.2',
    'hero.heading': 'Panel de Control del Rastreador',
    'hero.sub': 'Gestione conectores, pipelines multietapa, trabajos de rastreo, informes de estado e historial y manifiestos GitOps en un solo lugar.',
    'hero.manageJobs': '+ Gestionar Trabajos',
    'hero.liveStatus': 'Estado en Vivo',
    'hero.gitops': 'GitOps YAML',
    'dashboard.runtimeTitle': 'Estado del Entorno y API',
    'dashboard.heapLabel': 'Uso de Memoria Heap JVM',
    'dashboard.recentJobs': 'Trabajos Recientes',
    'dashboard.viewAll': 'Ver Todos →',
    'toolbar.refresh': 'Actualizar',
    'toolbar.create': '+ Crear Nuevo',
    'toolbar.testAll': 'Probar Conexiones',
    'toolbar.searchPlaceholder': 'Filtrar filas de la tabla...',
    'toolbar.autoRefresh': 'Auto-actualizar (5s)',
    'report.run': 'Ejecutar Informe',
    'report.exportCsv': 'Exportar CSV',
    'report.exportJson': 'Exportar JSON',
    'report.errorsOnly': 'Solo Errores',
    'report.toggleChart': 'Mostrar Gráfico',
    'config.load': 'Cargar Topología Actual',
    'config.download': 'Descargar',
    'config.copy': 'Copiar',
    'config.dryRun': 'Validar (Dry-Run)',
    'config.apply': 'Aplicar Importación',
  },
  ja: {
    'brand.sub': '管理コンソール • API v2',
    'nav.overview': '概要',
    'nav.group.outputs': '出力',
    'nav.transformations': '変換コネクション',
    'nav.outputs': '出力コネクション',
    'nav.group.authorities': '権限',
    'nav.authorityGroups': '権限グループ',
    'nav.mappings': 'ユーザーマッピング',
    'nav.authorities': '権限コネクション',
    'nav.group.repositories': 'リポジトリ',
    'nav.repositories': 'リポジトリコネクション',
    'nav.notifications': '通知コネクション',
    'nav.group.jobs': 'ジョブ',
    'nav.jobs': 'ジョブ一覧',
    'nav.jobStatuses': 'ステータスとジョブ管理',
    'nav.group.statusReports': 'ステータスレポート',
    'nav.reportDocument': 'ドキュメントステータス',
    'nav.reportQueue': 'キューステータス',
    'nav.group.historyReports': '履歴レポート',
    'nav.reportSimple': '簡易履歴',
    'nav.reportMaxActivity': '最大アクティビティ',
    'nav.reportMaxBandwidth': '最大帯域幅',
    'nav.reportResult': '結果ヒストグラム',
    'nav.group.gitops': 'GitOps',
    'nav.config': 'コードとしての構成',
    'topbar.quickJump': 'クイック移動',
    'topbar.activityTail': 'ライブ履歴',
    'topbar.signIn': 'サインイン',
    'topbar.signOut': 'サインアウト',
    'hero.eyebrow': 'Apache ManifoldCF • Spring Boot 4.2',
    'hero.heading': 'クローラー管理プレーン',
    'hero.sub': 'コネクタ、マルチステージパイプライン、クロールジョブ、レポート、宣言的GitOpsマニフェストを一元管理します。',
    'hero.manageJobs': '+ ジョブ管理',
    'hero.liveStatus': 'ライブステータス',
    'hero.gitops': 'GitOps YAML',
    'dashboard.runtimeTitle': 'ランタイムとAPI状態',
    'dashboard.heapLabel': 'JVM ヒープ使用量',
    'dashboard.recentJobs': '最近のクロールジョブ',
    'dashboard.viewAll': 'すべて表示 →',
    'toolbar.refresh': '更新',
    'toolbar.create': '+ 新規作成',
    'toolbar.testAll': '全接続テスト',
    'toolbar.searchPlaceholder': 'テーブル行をフィルター...',
    'toolbar.autoRefresh': '自動更新 (5秒)',
    'report.run': 'レポート実行',
    'report.exportCsv': 'CSV出力',
    'report.exportJson': 'JSON出力',
    'report.errorsOnly': 'エラーのみ',
    'report.toggleChart': 'グラフ表示',
    'config.load': '現在の構成を読込',
    'config.download': 'ダウンロード',
    'config.copy': 'コピー',
    'config.dryRun': 'ドライラン検証',
    'config.apply': 'インポート適用',
  },
  zh: {
    'brand.sub': '管理控制台 • API v2',
    'nav.overview': '概览',
    'nav.group.outputs': '输出',
    'nav.transformations': '转换连接',
    'nav.outputs': '输出连接',
    'nav.group.authorities': '权限',
    'nav.authorityGroups': '权限组',
    'nav.mappings': '用户映射',
    'nav.authorities': '权限连接',
    'nav.group.repositories': '存储库',
    'nav.repositories': '存储库连接',
    'nav.notifications': '通知连接',
    'nav.group.jobs': '任务',
    'nav.jobs': '所有任务',
    'nav.jobStatuses': '状态与任务管理',
    'nav.group.statusReports': '状态报告',
    'nav.reportDocument': '文档状态',
    'nav.reportQueue': '队列状态',
    'nav.group.historyReports': '历史报告',
    'nav.reportSimple': '简单历史',
    'nav.reportMaxActivity': '最大活动',
    'nav.reportMaxBandwidth': '最大带宽',
    'nav.reportResult': '结果直方图',
    'nav.group.gitops': 'GitOps',
    'nav.config': '配置即代码',
    'topbar.quickJump': '快速跳转',
    'topbar.activityTail': '实时日志',
    'topbar.signIn': '登录',
    'topbar.signOut': '退出',
    'hero.eyebrow': 'Apache ManifoldCF • Spring Boot 4.2',
    'hero.heading': '爬虫控制平面',
    'hero.sub': '集中管理连接器、多阶段管道、抓取任务、状态与历史报告以及声明式 GitOps 配置清单。',
    'hero.manageJobs': '+ 管理任务',
    'hero.liveStatus': '实时状态',
    'hero.gitops': 'GitOps YAML',
    'dashboard.runtimeTitle': '运行时与 API 状态',
    'dashboard.heapLabel': 'JVM 堆内存使用率',
    'dashboard.recentJobs': '最近抓取任务',
    'dashboard.viewAll': '查看全部 →',
    'toolbar.refresh': '刷新',
    'toolbar.create': '+ 新建',
    'toolbar.testAll': '批量检测状态',
    'toolbar.searchPlaceholder': '筛选表格行...',
    'toolbar.autoRefresh': '自动刷新 (5秒)',
    'report.run': '运行报告',
    'report.exportCsv': '导出 CSV',
    'report.exportJson': '导出 JSON',
    'report.errorsOnly': '仅看错误',
    'report.toggleChart': '显示图表',
    'config.load': '加载当前拓扑',
    'config.download': '下载',
    'config.copy': '复制',
    'config.dryRun': '演练验证',
    'config.apply': '应用导入',
  },
};

function detectInitialLocale() {
  try {
    const saved = localStorage.getItem(LOCALE_STORAGE_KEY);
    if (saved && DICTIONARIES[saved]) return saved;
  } catch {
    // Ignore storage restriction
  }
  const nav = (navigator.language || 'en').slice(0, 2).toLowerCase();
  return DICTIONARIES[nav] ? nav : 'en';
}

let currentLocale = detectInitialLocale();

export function getLocale() {
  return currentLocale;
}

export function getAcceptLanguage() {
  return ACCEPT_LANGUAGES[currentLocale] || ACCEPT_LANGUAGES.en;
}

export function setLocale(locale) {
  if (!DICTIONARIES[locale]) return;
  currentLocale = locale;
  document.documentElement.lang = locale;
  try {
    localStorage.setItem(LOCALE_STORAGE_KEY, locale);
  } catch {
    // Ignore storage restriction
  }
  applyDomTranslations();
}

export function t(key, fallback = '') {
  return DICTIONARIES[currentLocale]?.[key] ?? DICTIONARIES.en[key] ?? fallback ?? key;
}

export function applyDomTranslations(root = document) {
  document.documentElement.lang = currentLocale;
  for (const node of root.querySelectorAll('[data-i18n]')) {
    const key = node.dataset.i18n;
    const translated = t(key, node.textContent);
    if (translated) node.textContent = translated;
  }
  for (const node of root.querySelectorAll('[data-i18n-placeholder]')) {
    const key = node.dataset.i18nPlaceholder;
    const translated = t(key, node.placeholder);
    if (translated) node.placeholder = translated;
  }
}
