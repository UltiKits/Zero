// Only content derived from shared repository files is configured here.
// Authored articles and their navigation live under content/docs/<locale>/.
export const sharedPages = [
  {
    path: "(documentation)/getting-started/installation.md",
    locale: "zh-CN",
    title: "安装 Zero",
    description: "选择发行包，使用 Maven Shade 打包，或让 Paper 在加载插件前解析依赖。",
    source: "docs/quickstart.zh-CN.md",
    split: "添加依赖"
  },
  {
    path: "(documentation)/getting-started/first-plugin.md",
    locale: "zh-CN",
    title: "创建第一个插件",
    description: "实现 HelloZero，在 Paper 上运行 /hello Alex 并验证配置文件。",
    source: "docs/quickstart.zh-CN.md",
    split: "创建插件"
  },
  {
    path: "development/adrs/index.md",
    source: "docs/adr/README.md",
    title: "Architecture decisions",
    description: "Follow how the project chose its module boundaries, platform interfaces and lifecycle."
  },
  {
    path: "(documentation)/getting-started/installation.md",
    title: "Install the library",
    description: "Pick one artifact and one access mode: shade the library or let Paper resolve it.",
    source: "docs/quickstart.md",
    split: "Add the library"
  },
  {
    path: "(documentation)/getting-started/first-plugin.md",
    title: "Your first plugin",
    description: "Extend ZeroPlugin and let the default scan find your components.",
    source: "docs/quickstart.md",
    split: "Create the plugin"
  },
  {
    path: "(documentation)/guides/migration-from-ultitools.md",
    title: "Migrating from UltiTools",
    description: "Port an UltiTools module, match APIs and plan a safe data migration.",
    source: "docs/migration/ultitools.md"
  },
  {
    path: "(documentation)/cookbook/index.md",
    title: "Cookbook",
    description: "Combine commands, services, data, UI and runtime features in your plugin.",
    source: "docs/cookbook.md"
  },
  {
    path: "(documentation)/cookbook/sample-plugin.md",
    title: "Sample plugin",
    description: "Build Zero Demo and try saved homes, paginated menus and item persistence on Paper.",
    source: "examples/zero-demo/README.md"
  },
  {
    path: "(documentation)/cookbook/libraries-sample.md",
    title: "Paper libraries sample",
    description: "Check that Paper can resolve Zero before loading your plugin.",
    source: "examples/zero-demo-libraries/README.md"
  },
  {
    path: "(documentation)/cookbook/plain-plugin-sample.md",
    title: "Plain JavaPlugin sample",
    description: "A command and a configuration on an ordinary JavaPlugin, without ZeroPlugin.",
    source: "examples/zero-plain/README.md"
  },
  {
    path: "(documentation)/advanced/compatibility.md",
    title: "Compatibility policy",
    description: "Platform promises, access modes, class loading, reload semantics, capacity and non-goals.",
    source: "COMPATIBILITY.md"
  },
  {
    path: "development/contributing.md",
    title: "Contributing",
    description: "Branches, commits, pull requests, review routing and the definition of done.",
    source: "CONTRIBUTING.md"
  },
  {
    path: "development/build-and-gates.md",
    title: "Build and gates",
    description: "Repository rules, toolchain, build commands and verification tasks.",
    source: "PROJECT.md"
  },
  {
    path: "development/architecture-rules.md",
    title: "Architecture rules",
    description: "Every rule, its checker, its owner and its current status.",
    source: "docs/architecture/rules.md"
  },
  {
    path: "development/repository-tree.md",
    title: "Repository tree",
    description: "Where to find each module and contract, and how the implementation differs from the original design.",
    source: "docs/architecture/current-tree.md"
  },
  {
    path: "development/owners.md",
    title: "Slice owners",
    description: "Who owns each slice and how review routing works.",
    source: "docs/architecture/owners.md"
  },
  {
    path: "development/technical-debt.md",
    title: "Technical debt",
    description: "Every accepted exception with its owner, expiry version and exit condition.",
    source: "docs/architecture/debt.md"
  },
  {
    path: "development/ultitools-gap-audit.md",
    title: "UltiTools gap audit",
    description: "The comparison against UltiTools, closed gaps and deferred capabilities.",
    source: "docs/architecture/ultitools-gap-audit.md"
  },
  {
    path: "development/error-codes.md",
    title: "Error codes",
    description: "The ZERO-* catalog, its segments and how diagnostics are logged.",
    source: "docs/error-codes/README.md"
  },
  {
    path: "development/deprecation.md",
    title: "Deprecation policy",
    description: "The deprecation and breaking-change ledger.",
    source: "docs/deprecation.md"
  },
  {
    path: "development/benchmarks.md",
    title: "Benchmarks",
    description: "The benchmark methodology and the smoke baseline.",
    source: "docs/benchmarks.md"
  },
  {
    path: "development/design-record.md",
    title: "Design record",
    description: "The original Chinese design document, kept as the intent record and superseded by the ADRs.",
    source: "docs/ultikits-zero-design.md",
    note: "Historical proposal in Chinese. For current package names and supported behavior, follow the repository tree, accepted decisions and compatibility policy."
  },
  {
    path: "development/changelog.md",
    title: "Changelog",
    description: "What changed in each release.",
    source: "CHANGELOG.md"
  }
];

export const apiCatalogs = {
  entry: {
    slice: "entry"
  },
  commands: {
    slice: "command"
  },
  configuration: {
    slice: "config"
  },
  messages: {
    slice: "text"
  },
  items: {
    slice: "item"
  },
  data: {
    slice: "data"
  },
  ui: {
    slice: "ui"
  },
  runtime: {
    slice: "runtime",
    types: [
      "Affinity",
      "Autowired",
      "Component",
      "Diagnostic",
      "Diagnostics",
      "ErrorCode",
      "ListenerRegistrar",
      "Name",
      "PlayerCache",
      "PostConstruct",
      "PreDestroy",
      "Priority",
      "ReloadReport",
      "RuntimeBackend",
      "Scheduled",
      "Scheduler",
      "Service",
      "TaskHandle",
      "Ticks",
      "ZeroException",
      "ZeroListener"
    ]
  },
  execution: {
    slice: "runtime",
    types: [
      "Execution",
      "ExecutionService",
      "Executor"
    ]
  },
  signals: {
    slice: "runtime",
    types: [
      "AsyncSignal",
      "AsyncValue",
      "ReadOnlySignal",
      "Ref",
      "Signal",
      "SignalScope",
      "Subscription"
    ]
  },
  selection: {
    slice: "runtime",
    types: [
      "EntityHandle",
      "Handle",
      "LiveSelection",
      "NumericProperty",
      "PlayerHandle",
      "ReadOnlyProperty",
      "Selection",
      "SelectionService",
      "SingleSelection",
      "SnapshotSelection"
    ]
  }
};
