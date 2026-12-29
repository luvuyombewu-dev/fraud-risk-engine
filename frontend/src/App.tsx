import { useCallback, useEffect, useRef, useState, type FormEvent, type ReactNode } from 'react'
import {
  Activity, AlertCircle, ArrowUpRight, BookOpen, CheckCircle2, ChevronDown,
  ChevronRight, CircleHelp, ClipboardList, Clock3, Database, FileClock, Filter,
  Gauge, LayoutDashboard, LockKeyhole, LogOut, Plus, RefreshCw, Search, Shield,
  ShieldAlert, ShieldCheck, SlidersHorizontal, UserRound, X,
} from 'lucide-react'
import { ApiClient, asPage, formatDate, money, type Credentials } from './api'
import { oidcConfigurationError, oidcEnabled, oidcManager, oidcDisplayName } from './oidc'
import type { User } from 'oidc-client-ts'

type Screen = 'overview' | 'transactions' | 'investigations' | 'rules' | 'replays'
type AnyRecord = Record<string, unknown>
type RuleSet = { ruleSetVersionId: string; versionNumber: number; status: string; description?: string; createdBy?: string; createdAt?: string; publishedAt?: string }
type Investigation = { investigationCaseId: string; riskDecisionId: string; transactionId: string; riskOutcome: string; riskScore: number; status: string; assignedTo?: string; createdAt?: string; ruleSetVersionNumber?: number }
type ReplayRun = { replayRunId: string; ruleSetVersionId: string; status: string; transactionsScanned: number; passCount: number; reviewCount: number; blockCount: number; createdAt?: string; completedAt?: string }
type RiskRule = { riskRuleId: string; ruleSetVersionId: string; ruleCode: string; name: string; description?: string; conditionConfig: unknown; score: number; enabled: boolean; createdAt?: string }

const navItems: { id: Screen; label: string; icon: typeof LayoutDashboard; note?: string }[] = [
  { id: 'overview', label: 'Overview', icon: LayoutDashboard },
  { id: 'transactions', label: 'Transactions', icon: Activity },
  { id: 'investigations', label: 'Investigations', icon: ClipboardList },
  { id: 'rules', label: 'Risk rules', icon: SlidersHorizontal },
  { id: 'replays', label: 'Replay lab', icon: FileClock, note: 'NEW' },
]

function classNames(...values: (string | false | undefined)[]) { return values.filter(Boolean).join(' ') }
function text(value: unknown, fallback = '—') { return value === null || value === undefined || value === '' ? fallback : String(value) }
function outcomeClass(value?: string) {
  const key = (value || '').toUpperCase()
  if (key === 'PASS') return 'status-pass'
  if (key === 'REVIEW') return 'status-review'
  if (key === 'BLOCK') return 'status-block'
  if (key === 'RESOLVED' || key === 'PUBLISHED' || key === 'COMPLETED') return 'status-pass'
  if (key === 'OPEN' || key === 'IN_PROGRESS' || key === 'DRAFT' || key === 'RUNNING') return 'status-review'
  return 'status-neutral'
}
function Status({ value }: { value?: string }) { return <span className={`status-pill ${outcomeClass(value)}`}><i />{text(value, 'UNKNOWN').replaceAll('_', ' ')}</span> }
function EmptyState({ title, description }: { title: string; description: string }) { return <div className="empty-state"><div className="empty-icon"><Database size={22} /></div><strong>{title}</strong><p>{description}</p></div> }
function LoadingLine() { return <div className="loading-line"><span /></div> }
function SectionTitle({ eyebrow, title, description, action }: { eyebrow: string; title: string; description: string; action?: ReactNode }) {
  return <div className="section-title"><div><div className="eyebrow">{eyebrow}</div><h1>{title}</h1><p>{description}</p></div>{action}</div>
}
function MetricCard({ label, value, helper, icon: Icon, tone = 'blue' }: { label: string; value: string | number; helper: string; icon: typeof Activity; tone?: string }) {
  return <div className="metric-card"><div className="metric-top"><span>{label}</span><span className={`metric-icon tone-${tone}`}><Icon size={18} /></span></div><div className="metric-value">{value}</div><div className="metric-helper">{helper}</div></div>
}
function JsonPanel({ value }: { value: unknown }) { return <pre className="json-panel">{JSON.stringify(value, null, 2)}</pre> }

function readMetric(source: unknown, paths: string[]): string | number {
  if (!source || typeof source !== 'object') return '—'
  const root = source as AnyRecord
  for (const path of paths) {
    let value: unknown = root
    for (const segment of path.split('.')) {
      if (!value || typeof value !== 'object') { value = undefined; break }
      value = (value as AnyRecord)[segment]
    }
    if (typeof value === 'number' || (typeof value === 'string' && value.trim() !== '' && Number.isFinite(Number(value)))) return value as string | number
  }
  return '—'
}

export default function App() {
  const [credentials, setCredentials] = useState<Credentials | null>(null)
  const [loginUsername, setLoginUsername] = useState('')
  const [loginPassword, setLoginPassword] = useState('')
  const [loginError, setLoginError] = useState('')
  const [connecting, setConnecting] = useState(false)
  const [screen, setScreen] = useState<Screen>('overview')
  const [api, setApi] = useState<ApiClient | null>(null)
  const [notice, setNotice] = useState<{ type: 'error' | 'success'; message: string } | null>(null)
  const [lastUpdated, setLastUpdated] = useState<Date | null>(null)
  const oidcCallbackPromise = useRef<Promise<User> | null>(null)

  const activateOidcUser = (user: User) => {
    if (user.expired || !user.access_token) {
      throw new Error('The identity provider returned an expired or incomplete access token.')
    }
    const username = oidcDisplayName(user)
    setCredentials({ username, password: '' })
    setApi(new ApiClient({ accessToken: user.access_token }))
    setLoginError('')
    setNotice({ type: 'success', message: 'Authenticated with your organisation identity provider.' })
  }

  useEffect(() => {
    if (!oidcEnabled) return
    const manager = oidcManager
    if (!manager) {
      setLoginError(oidcConfigurationError)
      return
    }

    let active = true
    const clearExpiredSession = () => {
      void manager.removeUser()
      if (active) {
        setCredentials(null)
        setApi(null)
        setNotice(null)
        setLoginError('Your access token expired. Sign in again to continue.')
      }
    }
    manager.events.addAccessTokenExpired(clearExpiredSession)

    const restoreSession = async () => {
      setConnecting(true)
      try {
        if (window.location.pathname === '/auth/callback') {
          // React StrictMode replays effects in development; share one callback
          // exchange so the one-time OIDC state cannot be consumed twice.
          oidcCallbackPromise.current ??= manager.signinRedirectCallback()
          const user = await oidcCallbackPromise.current
          window.history.replaceState({}, document.title, '/')
          if (active) activateOidcUser(user)
          return
        }

        const user = await manager.getUser()
        if (!active) return
        if (user && !user.expired && user.access_token) {
          activateOidcUser(user)
        } else if (user) {
          await manager.removeUser()
        }
      } catch (error) {
        if (active) setLoginError(error instanceof Error
          ? error.message
          : 'OIDC sign-in could not be completed. Check the identity-provider configuration.')
      } finally {
        if (active) setConnecting(false)
      }
    }

    void restoreSession()
    return () => {
      active = false
      manager.events.removeAccessTokenExpired(clearExpiredSession)
    }
  }, [])

  const connect = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault()
    if (oidcEnabled) {
      setLoginError('HTTP Basic sign-in is disabled when OIDC mode is enabled.')
      return
    }

    const formData = new FormData(event.currentTarget)
    const username = String(formData.get('username') ?? '').trim()
    const password = String(formData.get('password') ?? '')
    if (!username || !password) {
      setLoginError('Enter both your risk administrator username and password.')
      return
    }

    setConnecting(true)
    setLoginError('')
    const client = new ApiClient({ username, password })
    try {
      await client.get('/api/v1/csrf')
      setCredentials({ username, password })
      setApi(client)
      setNotice({ type: 'success', message: 'Connected to the local Fraud Risk Engine API.' })
    } catch (error) {
      setLoginError(error instanceof Error ? error.message : 'Could not connect. Check credentials and backend availability.')
    } finally {
      setConnecting(false)
    }
  }

  const beginOidcSignIn = async () => {
    const manager = oidcManager
    if (!oidcEnabled || !manager) {
      setLoginError(oidcConfigurationError || 'OIDC sign-in is not configured.')
      return
    }
    setConnecting(true)
    setLoginError('')
    try {
      await manager.signinRedirect()
    } catch (error) {
      setLoginError(error instanceof Error ? error.message : 'Could not contact the identity provider.')
      setConnecting(false)
    }
  }

  const notify = (type: 'error' | 'success', message: string) => {
    setNotice({ type, message })
    window.setTimeout(() => setNotice((current) => current?.message === message ? null : current), 5500)
  }

  const disconnect = () => {
    const manager = oidcManager
    if (oidcEnabled && manager) {
      setCredentials(null)
      setApi(null)
      setNotice(null)
      void manager.signoutRedirect().catch((error) => {
        setLoginError(error instanceof Error ? error.message : 'The identity-provider sign-out failed.')
      })
      return
    }
    setCredentials(null)
    setApi(null)
    setLoginPassword('')
    setNotice(null)
  }

  const navigate = (next: Screen) => { setScreen(next); setNotice(null) }

  return <>
    {!api || !credentials ? <LoginScreen
      username={loginUsername}
      password={loginPassword}
      setUsername={setLoginUsername}
      setPassword={setLoginPassword}
      onSubmit={connect}
      onOidcSignIn={beginOidcSignIn}
      oidcEnabled={oidcEnabled}
      oidcConfigured={Boolean(oidcManager)}
      busy={connecting}
      error={loginError}
    /> :
      <div className="app-shell">
        <aside className="sidebar">
          <div className="brand"><div className="brand-mark"><Shield size={21} /></div><div><strong>FRAUD<span>/</span>RISK</strong><small>ENGINE CONSOLE</small></div></div>
          <div className="workspace-switch"><div className="workspace-avatar">FR</div><div><strong>Risk operations</strong><small>{oidcEnabled ? 'OIDC protected workspace' : 'Local demo workspace'}</small></div><ChevronDown size={15} /></div>
          <div className="nav-caption">WORKSPACE</div>
          <nav className="main-nav">{navItems.map((item) => <button key={item.id} onClick={() => navigate(item.id)} className={classNames('nav-link', screen === item.id && 'active')}><item.icon size={18} /><span>{item.label}</span>{item.note && <em>{item.note}</em>}</button>)}</nav>
          <div className="sidebar-bottom"><div className="system-card"><div className="system-indicator"><span /> API SESSION ACTIVE</div><div className="system-copy">Authenticated as <b>{credentials.username}</b></div><div className="system-foot"><span><LockKeyhole size={12} /> {oidcEnabled ? 'OIDC bearer' : 'HTTP Basic'}</span><span>{oidcEnabled ? 'Token in memory' : 'CSRF protected'}</span></div></div><button className="nav-link logout-link" onClick={disconnect}><LogOut size={17} />Sign out</button></div>
        </aside>
        <main className="main-area">
          <header className="topbar"><div className="crumb"><span>Operations</span><ChevronRight size={14} /><strong>{navItems.find((item) => item.id === screen)?.label}</strong></div><div className="topbar-right"><span className="live-indicator"><i /> API CONNECTED</span><span className="topbar-divider" /><button className="icon-button" title="Help"><CircleHelp size={18} /></button><div className="user-chip"><div className="user-avatar"><UserRound size={15} /></div><span>{credentials.username}</span></div></div></header>
          <div className="content-area">
            {notice && <div className={`notice ${notice.type}`}><span>{notice.type === 'error' ? <AlertCircle size={16} /> : <CheckCircle2 size={16} />}{notice.message}</span><button onClick={() => setNotice(null)}><X size={15} /></button></div>}
            {screen === 'overview' && <Overview api={api} onNavigate={navigate} notify={notify} lastUpdated={lastUpdated} setLastUpdated={setLastUpdated} />}
            {screen === 'transactions' && <Transactions api={api} notify={notify} />}
            {screen === 'investigations' && <Investigations api={api} notify={notify} />}
            {screen === 'rules' && <Rules api={api} notify={notify} />}
            {screen === 'replays' && <Replays api={api} notify={notify} />}
          </div>
          <footer className="footer"><span>FRAUD RISK ENGINE <b>•</b> {oidcEnabled ? 'OIDC AUTHENTICATED' : 'LOCAL DEMO ENVIRONMENT'}</span><span>API: <b>127.0.0.1:8081</b> <b>•</b> UI: <b>5173</b></span></footer>
        </main>
      </div>}
  </>
}

function LoginScreen({ username, password, setUsername, setPassword, onSubmit, onOidcSignIn, oidcEnabled: useOidc, oidcConfigured, busy, error }: {
  username: string
  password: string
  setUsername: (v: string) => void
  setPassword: (v: string) => void
  onSubmit: (e: FormEvent<HTMLFormElement>) => void
  onOidcSignIn: () => void
  oidcEnabled: boolean
  oidcConfigured: boolean
  busy: boolean
  error: string
}) {
  return <div className="login-screen"><div className="login-decoration"><div className="orb orb-one" /><div className="orb orb-two" /><div className="login-grid" /><div className="login-brand"><div className="brand-mark large"><Shield size={26} /></div><div><strong>FRAUD<span>/</span>RISK</strong><small>ENGINE CONSOLE</small></div></div><div className="login-message"><div className="eyebrow light">REAL-TIME RISK INTELLIGENCE</div><h1>Decisioning with<br /><span>confidence.</span></h1><p>Monitor transaction risk, manage investigations and validate rule strategies from one operational workspace.</p><div className="login-proof"><div><ShieldCheck size={17} /> Deterministic rule engine</div><div><Activity size={17} /> Event-driven processing</div><div><Database size={17} /> Auditable decision history</div></div></div><div className="login-bottom">SECURE OPERATIONS ENVIRONMENT <span>•</span> BUILD 1.0</div></div><div className="login-panel"><div className="login-card"><div className="eyebrow">WELCOME BACK</div><h2>Sign in to your workspace</h2><p className="login-subtitle">{useOidc ? 'Sign in through your organisation identity provider.' : 'Local development sign-in. HTTP Basic is disabled in production mode.'}</p>
    {error && <div className="form-error"><AlertCircle size={15} />{error}</div>}
    {useOidc ? <button className="primary-button full" type="button" onClick={onOidcSignIn} disabled={busy || !oidcConfigured}>{busy ? <><RefreshCw size={16} className="spin" /> Connecting…</> : <>Continue with organisation sign-in <ArrowUpRight size={16} /></>}</button> :
      <form onSubmit={onSubmit} className="login-form"><label>Username<input name="username" autoComplete="username" value={username} onChange={(e) => setUsername(e.target.value)} placeholder="Risk administrator" required /></label><label>Password<input name="password" autoComplete="current-password" type="password" value={password} onChange={(e) => setPassword(e.target.value)} placeholder="Enter password" required /></label><button className="primary-button full" type="submit" disabled={busy}>{busy ? <><RefreshCw size={16} className="spin" /> Connecting…</> : <>Authenticate <ArrowUpRight size={16} /></>}</button></form>}
    <div className="login-security"><LockKeyhole size={14} /><span>{useOidc ? 'Authorization Code + PKCE · Bearer token held in memory' : 'Local HTTP Basic authentication · CSRF protection · Credentials held in memory only'}</span></div></div><div className="login-panel-foot">Need access? Contact your system administrator.</div></div></div>
}

function useLoad<T>(loader: () => Promise<T>, deps: unknown[]) {
  const [data, setData] = useState<T | null>(null)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const reload = useCallback(async () => {
    setLoading(true); setError('')
    try { setData(await loader()) } catch (e) { setError(e instanceof Error ? e.message : 'Request failed') }
    finally { setLoading(false) }
  // eslint-disable-next-line react-hooks/exhaustive-deps
  }, deps)
  useEffect(() => { void reload() }, [reload])
  return { data, loading, error, reload }
}

function Overview({ api, onNavigate, notify, lastUpdated, setLastUpdated }: { api: ApiClient; onNavigate: (screen: Screen) => void; notify: (type: 'error' | 'success', message: string) => void; lastUpdated: Date | null; setLastUpdated: (date: Date) => void }) {
  const [refreshing, setRefreshing] = useState(false)
  const [ruleSets, setRuleSets] = useState<RuleSet[]>([])
  const [active, setActive] = useState<RuleSet | null>(null)
  const [cases, setCases] = useState<Investigation[]>([])
  const [caseTotal, setCaseTotal] = useState(0)
  const [replayTotal, setReplayTotal] = useState(0)
  const [summary, setSummary] = useState<AnyRecord | null>(null)
  const [error, setError] = useState('')
  const load = useCallback(async () => {
    setRefreshing(true); setError('')
    const results = await Promise.allSettled([
      api.get<unknown>('/api/v1/admin/risk-rule-sets?page=0&size=100&sort=versionNumber,desc'),
      api.get<RuleSet>('/api/v1/admin/risk-rule-sets/active'),
      api.get<unknown>('/api/v1/admin/investigations?page=0&size=100&sort=createdAt,desc'),
      api.get<unknown>('/api/v1/admin/replays?page=0&size=100&sort=createdAt,desc'),
      api.get<unknown>('/api/v1/admin/dashboard/summary'),
    ])
    const failures: string[] = []
    if (results[0].status === 'fulfilled') setRuleSets(asPage<RuleSet>(results[0].value).content); else failures.push(`Rule sets: ${String(results[0].reason)}`)
    if (results[1].status === 'fulfilled') setActive(results[1].value); else setActive(null)
    if (results[2].status === 'fulfilled') { const page = asPage<Investigation>(results[2].value); setCases(page.content); setCaseTotal(page.totalElements) } else failures.push(`Investigations: ${String(results[2].reason)}`)
    if (results[3].status === 'fulfilled') setReplayTotal(asPage<ReplayRun>(results[3].value).totalElements); else failures.push(`Replays: ${String(results[3].reason)}`)
    if (results[4].status === 'fulfilled' && results[4].value && typeof results[4].value === 'object') setSummary(results[4].value as AnyRecord)
    else {
      setSummary(null)
      const reason = results[4].status === 'rejected' ? String(results[4].reason) : 'The endpoint returned an unexpected response.'
      failures.push(`Dashboard summary: ${reason}`)
    }
    setError(failures.join(' · ')); setLastUpdated(new Date()); setRefreshing(false)
  }, [api, setLastUpdated])
  useEffect(() => { void load() }, [load])
  const openCount = cases.filter((item) => item.status === 'OPEN' || item.status === 'IN_PROGRESS').length
  const labelledCases = cases.filter((item) => 'resolution' in item || 'investigationResolution' in item) as (Investigation & AnyRecord)[]
  const resolutionOf = (item: Investigation & AnyRecord) => String(item.resolution || item.investigationResolution || '').toUpperCase()
  const confirmedFraud = labelledCases.filter((item) => resolutionOf(item) === 'CONFIRMED_FRAUD').length
  const confirmedLegitimate = labelledCases.filter((item) => resolutionOf(item) === 'CONFIRMED_LEGITIMATE').length
  const inconclusive = labelledCases.filter((item) => resolutionOf(item) === 'INCONCLUSIVE').length
  const passCount = readMetric(summary, ['passCount', 'passedCount', 'passDecisions', 'decisionCounts.PASS'])
  const reviewCount = readMetric(summary, ['reviewCount', 'reviewDecisions', 'decisionCounts.REVIEW'])
  const blockCount = readMetric(summary, ['blockCount', 'blockedCount', 'blockDecisions', 'decisionCounts.BLOCK'])
  const evaluatedCount = readMetric(summary, ['evaluatedTransactions', 'evaluatedTransactionCount', 'totalEvaluatedTransactions'])
  const totalTransactions = readMetric(summary, ['totalTransactions', 'transactionCount', 'totalTransactionCount'])
  return <>
    <SectionTitle eyebrow="RISK OPERATIONS / OVERVIEW" title="Risk operations overview" description="Live operational counts and recent work fetched from the Fraud Risk Engine APIs." action={<button className="secondary-button" onClick={() => void load()} disabled={refreshing}><RefreshCw size={15} className={refreshing ? 'spin' : ''} />Refresh data</button>} />
    {error && <div className="inline-warning"><AlertCircle size={15} />Some overview sources could not be loaded: {error}</div>}
    <div className="overview-banner"><div className="banner-icon"><ShieldCheck size={23} /></div><div className="banner-content"><span className="banner-kicker">ACTIVE DECISION POLICY</span><strong>{active ? `Rule set v${active.versionNumber}` : 'No active rule set reported'}</strong><span>{active ? `${active.status} · ${active.description || 'No description provided'}` : 'Activate a published rule set to enable live risk evaluation.'}</span></div><div className="banner-right"><Status value={active?.status || 'UNAVAILABLE'} /><button className="banner-link" onClick={() => onNavigate('rules')}>Manage rules <ArrowUpRight size={14} /></button></div></div>
    <div className="metric-grid"><MetricCard label="Transactions" value={totalTransactions} helper="Dashboard summary API" icon={Activity} /><MetricCard label="Evaluated" value={evaluatedCount} helper="Dashboard summary API" icon={Gauge} tone="violet" /><MetricCard label="PASS decisions" value={passCount} helper="Dashboard summary API" icon={CheckCircle2} tone="green" /><MetricCard label="REVIEW decisions" value={reviewCount} helper="Dashboard summary API" icon={ShieldAlert} tone="amber" /><MetricCard label="BLOCK decisions" value={blockCount} helper="Dashboard summary API" icon={Shield} tone="rose" /></div>
    <div className="metric-grid compact-grid"><MetricCard label="Confirmed fraud" value={labelledCases.length ? confirmedFraud : '—'} helper="Loaded cases with a confirmed label" icon={ShieldAlert} tone="rose" /><MetricCard label="Confirmed legitimate" value={labelledCases.length ? confirmedLegitimate : '—'} helper="Loaded cases with a confirmed label" icon={CheckCircle2} tone="green" /><MetricCard label="Inconclusive" value={labelledCases.length ? inconclusive : '—'} helper="Loaded cases with an inconclusive label" icon={CircleHelp} tone="amber" /></div>
    <div className="dashboard-grid"><section className="panel activity-panel"><div className="panel-heading"><div><h3>Recent investigations</h3><p>Latest cases received by the case management API</p></div><button className="text-button" onClick={() => onNavigate('investigations')}>View queue <ArrowUpRight size={14} /></button></div>{cases.length === 0 ? <EmptyState title="No investigation cases returned" description="Cases will appear here when risk decisions trigger review or block handling." /> : <div className="table-wrap"><table><thead><tr><th>TRANSACTION</th><th>OUTCOME</th><th>SCORE</th><th>STATUS</th><th>CREATED</th></tr></thead><tbody>{cases.slice(0, 6).map((item) => <tr key={item.investigationCaseId}><td><button className="table-link" onClick={() => onNavigate('investigations')}>{item.transactionId?.slice(0, 13)}…</button><small>{item.assignedTo || 'Unassigned'}</small></td><td><Status value={item.riskOutcome} /></td><td><b>{item.riskScore}</b><span className="muted"> / 100</span></td><td><Status value={item.status} /></td><td>{formatDate(item.createdAt)}</td></tr>)}</tbody></table></div>}</section><section className="panel rules-panel"><div className="panel-heading"><div><h3>Rule-set versions</h3><p>Version lifecycle overview</p></div><button className="icon-button subtle" onClick={() => onNavigate('rules')}><ArrowUpRight size={17} /></button></div>{ruleSets.length === 0 ? <EmptyState title="No versions returned" description="Create a draft rule set to begin managing decision policy." /> : <div className="version-list">{ruleSets.slice(0, 5).map((set) => <div className="version-row" key={set.ruleSetVersionId}><div className="version-symbol"><BookOpen size={16} /></div><div className="version-info"><strong>Version {set.versionNumber}</strong><small>{set.description || 'Risk rule configuration'}</small></div><Status value={set.status} /></div>)}</div>}<button className="secondary-button full-width" onClick={() => onNavigate('rules')}>Open rule management <ArrowUpRight size={14} /></button></section></div>
    <div className="bottom-meta"><span><span className="mini-dot" /> Values marked with an em dash are not included in the summary response.</span><span>Investigations: {caseTotal} · Open on loaded page: {openCount} · Replay runs: {replayTotal} · Adjudicated cases on loaded page: {labelledCases.length}</span></div>
    {summary && <details className="panel summary-json"><summary>Dashboard summary payload</summary><JsonPanel value={summary} /></details>}
    <div className="bottom-meta"><span>Last refreshed: {lastUpdated ? lastUpdated.toLocaleTimeString() : '—'}</span><span>Metrics are API-derived; no sample metrics are displayed.</span></div>
  </>
}

function Transactions({ api, notify }: { api: ApiClient; notify: (type: 'error' | 'success', message: string) => void }) {
  const [id, setId] = useState('')
  const [record, setRecord] = useState<unknown>(null)
  const [lookupLoading, setLookupLoading] = useState(false)
  const [historyLoading, setHistoryLoading] = useState(false)
  const [error, setError] = useState('')
  const [history, setHistory] = useState<AnyRecord[]>([])
  const [historyTotal, setHistoryTotal] = useState(0)
  const [historyPage, setHistoryPage] = useState(0)
  const [historyPages, setHistoryPages] = useState(0)
  const [statusFilter, setStatusFilter] = useState('')
  const [customerFilter, setCustomerFilter] = useState('')
  const pageSize = 20

  const loadHistory = useCallback(async (requestedPage = historyPage) => {
    setHistoryLoading(true); setError('')
    const params = new URLSearchParams({ page: String(requestedPage), size: String(pageSize), sort: 'occurredAt,desc' })
    if (statusFilter) params.set('status', statusFilter)
    if (customerFilter.trim()) params.set('customerId', customerFilter.trim())
    try {
      const value = await api.get<unknown>(`/api/v1/admin/transactions?${params.toString()}`)
      const page = asPage<AnyRecord>(value)
      const pageRecord = value && typeof value === 'object' ? value as AnyRecord : {}
      setHistory(page.content); setHistoryTotal(page.totalElements); setHistoryPage(requestedPage)
      setHistoryPages(typeof pageRecord.totalPages === 'number' ? pageRecord.totalPages : Math.ceil(page.totalElements / pageSize))
    } catch (e) { setError(e instanceof Error ? e.message : 'Could not load transaction history') }
    finally { setHistoryLoading(false) }
  }, [api, historyPage, statusFilter, customerFilter])
  useEffect(() => { void loadHistory(0) }, [statusFilter, customerFilter, api])

  const lookup = async (event: FormEvent) => {
    event.preventDefault(); setLookupLoading(true); setError(''); setRecord(null)
    try { const result = await api.get<unknown>(`/api/v1/transactions/${encodeURIComponent(id.trim())}`); setRecord(result); notify('success', 'Transaction loaded from the transaction API.') }
    catch (e) { setError(e instanceof Error ? e.message : 'Transaction lookup failed') }
    finally { setLookupLoading(false) }
  }
  const evaluate = async (transactionId?: string) => {
    const resolvedId = transactionId || (record && typeof record === 'object' ? String((record as AnyRecord).transactionId || id.trim()) : id.trim())
    if (!resolvedId) return
    setLookupLoading(true); setError('')
    try { const result = await api.post<unknown>(`/api/v1/transactions/${encodeURIComponent(resolvedId)}/evaluate`); setRecord((current: unknown) => ({ transaction: current, evaluation: result, status: 'EVALUATED' })); notify('success', 'Risk evaluation request completed.'); await loadHistory(historyPage) }
    catch (e) { setError(e instanceof Error ? e.message : 'Evaluation failed') }
    finally { setLookupLoading(false) }
  }
  const selectedStatus = record && typeof record === 'object'
    ? String((record as AnyRecord).status || ((record as AnyRecord).transaction as AnyRecord | undefined)?.status || '')
    : ''
  const canEvaluateSelected = selectedStatus.toUpperCase() === 'RECEIVED'
  const openRow = (row: AnyRecord) => { const transactionId = String(row.transactionId || ''); setId(transactionId); setRecord(row) }
  const customerLabel = (row: AnyRecord) => text(row.customerReference || row.customerId || (row.customer as AnyRecord | undefined)?.customerReference || (row.customer as AnyRecord | undefined)?.customerId)
  return <>
    <SectionTitle eyebrow="MONITORING / TRANSACTIONS" title="Transaction monitoring" description="Search recorded transactions, filter transaction history and inspect individual risk evaluations." action={<button className="secondary-button" onClick={() => void loadHistory(historyPage)} disabled={historyLoading}><RefreshCw size={15} className={historyLoading ? 'spin' : ''} />Refresh history</button>} />
    <section className="panel lookup-panel"><div className="lookup-intro"><div className="lookup-symbol"><Search size={21} /></div><div><h3>Find a transaction</h3><p>Load a transaction by its UUID, inspect its stored attributes and request a risk evaluation.</p></div></div><form className="lookup-form" onSubmit={lookup}><input value={id} onChange={(e) => setId(e.target.value)} placeholder="Enter transaction UUID" required /><button className="primary-button" disabled={lookupLoading || !id.trim()}>{lookupLoading ? <RefreshCw size={15} className="spin" /> : <Search size={15} />}Lookup transaction</button></form>{error && <div className="form-error"><AlertCircle size={15} />{error}</div>}</section>
    {record !== null && <section className="panel result-panel"><div className="panel-heading"><div><h3>Transaction response</h3><p>Selected transaction or raw API response</p></div><button className="secondary-button" onClick={() => void evaluate()} disabled={lookupLoading || !canEvaluateSelected}><Gauge size={15} />Evaluate risk</button></div><JsonPanel value={record} /></section>}
    <section className="panel table-panel transaction-history-panel"><div className="panel-heading"><div><h3>Transaction history</h3><p>{historyTotal.toLocaleString()} records reported by the admin transaction API</p></div><span className="count-badge">{historyTotal.toLocaleString()}</span></div>
      <div className="toolbar transaction-filters"><div className="filter-select"><Filter size={15} /><select value={statusFilter} onChange={(e) => setStatusFilter(e.target.value)}><option value="">All statuses</option><option value="RECEIVED">Received</option><option value="EVALUATED">Evaluated</option></select><ChevronDown size={14} /></div><input value={customerFilter} onChange={(e) => setCustomerFilter(e.target.value)} placeholder="Filter by customer UUID" /><button className="secondary-button compact" onClick={() => { setHistoryPage(0); void loadHistory(0) }} disabled={historyLoading}>Apply filters</button><span className="result-count">Page {historyPages === 0 ? 0 : historyPage + 1} of {historyPages}</span></div>
      {historyLoading ? <LoadingLine /> : history.length === 0 ? <EmptyState title="No transactions returned" description="Create a transaction or change the filters to see recorded activity." /> : <div className="table-wrap"><table><thead><tr><th>TRANSACTION</th><th>CUSTOMER</th><th>AMOUNT</th><th>CHANNEL</th><th>STATUS</th><th>OCCURRED</th><th /></tr></thead><tbody>{history.map((row, index) => <tr key={String(row.transactionId || index)}><td><b>{text(row.transactionId).slice(0, 14)}…</b><small>{text(row.externalReference)}</small></td><td>{customerLabel(row)}</td><td>{money(row.amount as number | string | undefined, text(row.currency, 'ZAR'))}</td><td>{text(row.channel)}</td><td><Status value={text(row.status)} /></td><td>{formatDate(text(row.occurredAt, ''))}</td><td><button className="row-action" onClick={() => openRow(row)}>Inspect <ArrowUpRight size={13} /></button><button className="text-button" onClick={() => void evaluate(String(row.transactionId || ''))} disabled={!row.transactionId || lookupLoading || String(row.status).toUpperCase() !== 'RECEIVED'}>Evaluate</button></td></tr>)}</tbody></table></div>}
      <div className="bottom-meta"><span>Showing {history.length} of {historyTotal.toLocaleString()} transactions</span><span className="pagination-actions"><button className="secondary-button compact" onClick={() => void loadHistory(Math.max(0, historyPage - 1))} disabled={historyLoading || historyPage <= 0}>Previous</button><button className="secondary-button compact" onClick={() => void loadHistory(historyPage + 1)} disabled={historyLoading || historyPage + 1 >= historyPages}>Next</button></span></div>
    </section>
  </>
}

function Investigations({ api, notify }: { api: ApiClient; notify: (type: 'error' | 'success', message: string) => void }) {
  const [status, setStatus] = useState('')
  const [pageData, setPageData] = useState<Investigation[]>([])
  const [total, setTotal] = useState(0)
  const [loading, setLoading] = useState(false)
  const [selected, setSelected] = useState<AnyRecord | null>(null)
  const [detailLoading, setDetailLoading] = useState(false)
  const [assignee, setAssignee] = useState('')
  const [note, setNote] = useState('')
  const [resolution, setResolution] = useState('CONFIRMED_FRAUD')
  const [resolutionNote, setResolutionNote] = useState('')
  const [error, setError] = useState('')
  const load = useCallback(async () => { setLoading(true); setError(''); try { const suffix = status ? `&status=${encodeURIComponent(status)}` : ''; const value = await api.get<unknown>(`/api/v1/admin/investigations?page=0&size=100&sort=createdAt,desc${suffix}`); const page = asPage<Investigation>(value); setPageData(page.content); setTotal(page.totalElements) } catch (e) { setError(e instanceof Error ? e.message : 'Could not load investigation cases') } finally { setLoading(false) } }, [api, status])
  useEffect(() => { void load() }, [load])
  const openDetail = async (caseId: string) => { setDetailLoading(true); setSelected(null); try { setSelected(await api.get<AnyRecord>(`/api/v1/admin/investigations/${caseId}`)) } catch (e) { notify('error', e instanceof Error ? e.message : 'Could not load case') } finally { setDetailLoading(false) } }
  const runAction = async (path: string, body: unknown, message: string) => { if (!selected) return; const id = String((selected.investigationCase as AnyRecord)?.investigationCaseId || ''); try { const result = await api.request<AnyRecord>(`/api/v1/admin/investigations/${id}${path}`, { method: path === '/assignment' ? 'PATCH' : 'POST', body: JSON.stringify(body) }); if (path === '/assignment') setSelected(result); else await openDetail(id); notify('success', message); await load() } catch (e) { notify('error', e instanceof Error ? e.message : 'Action failed') } }
  const summary = (selected?.investigationCase || {}) as AnyRecord
  return <><SectionTitle eyebrow="CASE MANAGEMENT / INVESTIGATIONS" title="Investigation queue" description="Review flagged activity, assign ownership, document findings and resolve cases." action={<button className="secondary-button" onClick={() => void load()} disabled={loading}><RefreshCw size={15} className={loading ? 'spin' : ''} />Refresh</button>} />
    <div className="toolbar"><div className="filter-select"><Filter size={15} /><select value={status} onChange={(e) => setStatus(e.target.value)}><option value="">All statuses</option><option value="OPEN">Open</option><option value="IN_PROGRESS">In progress</option><option value="RESOLVED">Resolved</option></select><ChevronDown size={14} /></div><span className="result-count">{total} cases reported</span></div>
    {error && <div className="inline-warning"><AlertCircle size={15} />{error}</div>}
    <section className="panel table-panel">{loading ? <LoadingLine /> : pageData.length === 0 ? <EmptyState title="No cases found" description="No investigation cases match the selected filter." /> : <div className="table-wrap"><table><thead><tr><th>CASE / TRANSACTION</th><th>OUTCOME</th><th>RISK SCORE</th><th>ASSIGNEE</th><th>STATUS</th><th>CREATED</th><th /></tr></thead><tbody>{pageData.map((item) => <tr key={item.investigationCaseId}><td><b>{item.investigationCaseId.slice(0, 12)}…</b><small>{item.transactionId.slice(0, 14)}…</small></td><td><Status value={item.riskOutcome} /></td><td><span className="score-cell">{item.riskScore}<small>/100</small></span></td><td>{item.assignedTo || <span className="muted">Unassigned</span>}</td><td><Status value={item.status} /></td><td>{formatDate(item.createdAt)}</td><td><button className="row-action" onClick={() => void openDetail(item.investigationCaseId)}>Open <ArrowUpRight size={13} /></button></td></tr>)}</tbody></table></div>}</section>
    {(selected || detailLoading) && <div className="modal-backdrop" onMouseDown={(e) => { if (e.target === e.currentTarget) setSelected(null) }}><div className="detail-drawer"><div className="drawer-header"><div><div className="eyebrow">INVESTIGATION DETAIL</div><h2>Case workspace</h2></div><button className="icon-button" onClick={() => setSelected(null)}><X size={18} /></button></div>{detailLoading ? <LoadingLine /> : selected && <div className="drawer-content"><div className="detail-status-row"><Status value={text(summary.status)} /><span>Risk score <b>{text(summary.riskScore)}</b></span></div><div className="detail-grid"><div><small>CASE ID</small><b>{text(summary.investigationCaseId)}</b></div><div><small>TRANSACTION ID</small><b>{text((selected.transaction as AnyRecord)?.transactionId)}</b></div><div><small>OUTCOME</small><b>{text(summary.riskOutcome)}</b></div><div><small>ASSIGNED TO</small><b>{text(summary.assignedTo, 'Unassigned')}</b></div></div><h4>Assign case</h4><div className="inline-form"><input value={assignee} onChange={(e) => setAssignee(e.target.value)} placeholder="Analyst username" /><button className="secondary-button" onClick={() => void runAction('/assignment', { assignedTo: assignee }, 'Case assignment updated.')} disabled={!assignee.trim()}>Assign</button></div><h4>Add investigation note</h4><textarea value={note} onChange={(e) => setNote(e.target.value)} placeholder="Record your findings…" rows={3} /><button className="secondary-button" onClick={() => void runAction('/notes', { note }, 'Investigation note added.')} disabled={!note.trim()}>Save note</button><h4>Resolve case</h4><select className="field-select" value={resolution} onChange={(e) => setResolution(e.target.value)}><option value="CONFIRMED_FRAUD">Confirmed fraud</option><option value="CONFIRMED_LEGITIMATE">Confirmed legitimate</option><option value="INCONCLUSIVE">Inconclusive</option></select><textarea value={resolutionNote} onChange={(e) => setResolutionNote(e.target.value)} placeholder="Resolution notes…" rows={2} /><button className="primary-button" onClick={() => void runAction('/resolve', { resolution, notes: resolutionNote }, 'Investigation case resolved.')} disabled={!resolutionNote.trim()}>Resolve investigation</button><h4>Decision explanation</h4><JsonPanel value={selected.riskExplanation} /><h4>Audit events</h4>{Array.isArray(selected.events) ? <div className="timeline">{(selected.events as AnyRecord[]).map((event, index) => <div className="timeline-item" key={String(event.eventId || index)}><i /><div><b>{text(event.eventType)}</b><p>{text(event.description)}</p><small>{text(event.actor)} · {formatDate(text(event.createdAt, ''))}</small></div></div>)}</div> : <EmptyState title="No events" description="No audit events were returned." />}</div>}</div></div>}
  </>
}

function Rules({ api, notify }: { api: ApiClient; notify: (type: 'error' | 'success', message: string) => void }) {
  const [sets, setSets] = useState<RuleSet[]>([])
  const [active, setActive] = useState<RuleSet | null>(null)
  const [selected, setSelected] = useState('')
  const [rules, setRules] = useState<RiskRule[]>([])
  const [loading, setLoading] = useState(false)
  const [creating, setCreating] = useState(false)
  const [ruleCode, setRuleCode] = useState('')
  const [ruleName, setRuleName] = useState('')
  const [ruleScore, setRuleScore] = useState('30')
  const [condition, setCondition] = useState('{\n  "field": "amount",\n  "operator": "GT",\n  "value": 1000\n}')
  const [description, setDescription] = useState('')
  const [result, setResult] = useState<unknown>(null)
  const [error, setError] = useState('')
  const loadSets = useCallback(async () => { setLoading(true); setError(''); try { const [versions, current] = await Promise.all([api.get<unknown>('/api/v1/admin/risk-rule-sets?page=0&size=100&sort=versionNumber,desc'), api.get<RuleSet>('/api/v1/admin/risk-rule-sets/active').catch(() => null)]); const page = asPage<RuleSet>(versions); setSets(page.content); setActive(current); const chosen = selected || current?.ruleSetVersionId || page.content[0]?.ruleSetVersionId || ''; setSelected(chosen) } catch (e) { setError(e instanceof Error ? e.message : 'Could not load rule sets') } finally { setLoading(false) } }, [api, selected])
  useEffect(() => { void loadSets() }, [loadSets])
  const selectedSet = sets.find((item) => item.ruleSetVersionId === selected)
  const selectedIsDraft = selectedSet?.status === 'DRAFT'
  const selectedIsActive = active?.ruleSetVersionId === selected
  const canValidate = Boolean(selectedSet && selectedSet.status !== 'RETIRED')
  const canActivate = Boolean(selectedSet && selectedSet.status === 'PUBLISHED' && !selectedIsActive)
  const canRollback = Boolean(selectedSet && selectedSet.status === 'PUBLISHED' && active && selectedSet.versionNumber < active.versionNumber)
  const canRetire = Boolean(selectedSet && selectedSet.status === 'PUBLISHED' && !selectedIsActive)
  const loadRules = useCallback(async () => { if (!selected) { setRules([]); return } try { const value = await api.get<unknown>(`/api/v1/admin/risk-rule-sets/${selected}/rules`); setRules(Array.isArray(value) ? value as RiskRule[] : []) } catch (e) { setError(e instanceof Error ? e.message : 'Could not load rules') } }, [api, selected])
  useEffect(() => { void loadRules() }, [loadRules])
  const action = async (suffix: string, method: 'POST' | 'GET' = 'POST') => { if (!selected) return; try { const value = method === 'GET' ? await api.get<unknown>(`/api/v1/admin/risk-rule-sets/${selected}${suffix}`) : await api.post<unknown>(`/api/v1/admin/risk-rule-sets/${selected}${suffix}`); setResult(value); notify('success', suffix === '/validate' ? 'Rule-set validation completed.' : `Rule-set action ${suffix.slice(1)} completed.`); await loadSets(); await loadRules() } catch (e) { notify('error', e instanceof Error ? e.message : 'Rule-set action failed') } }
  const createDraft = async () => { try { const value = await api.post<RuleSet>('/api/v1/admin/risk-rule-sets', { description: description || 'New risk rule set' }); setDescription(''); notify('success', 'Draft rule set created.'); await loadSets(); if (value.ruleSetVersionId) setSelected(value.ruleSetVersionId) } catch (e) { notify('error', e instanceof Error ? e.message : 'Could not create draft') } }
  const createRule = async (event: FormEvent) => { event.preventDefault(); if (!selected) return; let parsed: unknown; try { parsed = JSON.parse(condition) } catch { notify('error', 'Condition configuration must be valid JSON.'); return } setCreating(true); try { await api.post(`/api/v1/admin/risk-rule-sets/${selected}/rules`, { ruleCode, name: ruleName, description: 'Created through operations console', conditionConfig: parsed, score: Number(ruleScore), enabled: true }); setRuleCode(''); setRuleName(''); notify('success', 'Risk rule created.'); await loadRules() } catch (e) { notify('error', e instanceof Error ? e.message : 'Could not create rule') } finally { setCreating(false) } }
  const toggleRule = async (rule: RiskRule) => { try { await api.patch(`/api/v1/admin/risk-rule-sets/${selected}/rules/${rule.riskRuleId}/enabled`, { enabled: !rule.enabled }); notify('success', `Rule ${rule.ruleCode} ${rule.enabled ? 'disabled' : 'enabled'}.`); await loadRules() } catch (e) { notify('error', e instanceof Error ? e.message : 'Could not update rule') } }
  return <><SectionTitle eyebrow="POLICY MANAGEMENT / RULES" title="Risk rule management" description="Manage versioned policies, validate configurations and control activation." action={<button className="secondary-button" onClick={() => void loadSets()} disabled={loading}><RefreshCw size={15} className={loading ? 'spin' : ''} />Refresh</button>} />
    {error && <div className="inline-warning"><AlertCircle size={15} />{error}</div>}
    <div className="rules-layout"><section className="panel version-panel"><div className="panel-heading"><div><h3>Rule-set versions</h3><p>Published policy lifecycle</p></div><span className="count-badge">{sets.length}</span></div><div className="create-draft"><input value={description} onChange={(e) => setDescription(e.target.value)} placeholder="New draft description" /><button className="primary-button compact" onClick={() => void createDraft()}><Plus size={15} />New draft</button></div>{loading ? <LoadingLine /> : <div className="version-list">{sets.map((set) => <button key={set.ruleSetVersionId} className={classNames('version-row selectable', selected === set.ruleSetVersionId && 'selected')} onClick={() => { setSelected(set.ruleSetVersionId); setResult(null) }}><div className="version-symbol"><BookOpen size={16} /></div><div className="version-info"><strong>Version {set.versionNumber} {active?.ruleSetVersionId === set.ruleSetVersionId && <span className="active-tag">ACTIVE</span>}</strong><small>{set.description || 'No description'}</small></div><Status value={set.status} /></button>)}</div>}</section><div className="rules-main"><section className="panel lifecycle-panel"><div className="panel-heading"><div><h3>Lifecycle controls</h3><p>{sets.find((item) => item.ruleSetVersionId === selected) ? `Selected version ${sets.find((item) => item.ruleSetVersionId === selected)?.versionNumber}` : 'Choose a rule set to manage'}</p></div></div><div className="action-grid"><button onClick={() => void action('/validate', 'GET')} disabled={!selected || !canValidate}>Validate</button><button onClick={() => void action('/publish')} disabled={!selectedIsDraft}>Publish</button><button onClick={() => void action('/activate')} disabled={!canActivate}>Activate</button><button onClick={() => void action('/rollback')} disabled={!canRollback}>Rollback</button><button className="danger-outline" onClick={() => void action('/retire')} disabled={!canRetire}>Retire</button></div>{result !== null && result !== undefined && <div className="api-result"><div className="api-result-heading">LATEST API RESPONSE <button onClick={() => setResult(null)}><X size={14} /></button></div><JsonPanel value={result} /></div>}</section><section className="panel"><div className="panel-heading"><div><h3>Configured rules</h3><p>Rules attached to the selected version</p></div><span className="count-badge">{rules.length}</span></div>{rules.length === 0 ? <EmptyState title="No rules returned" description="Create a rule for the selected draft or choose another version." /> : <div className="rules-list">{rules.map((rule) => <div className="rule-row" key={rule.riskRuleId}><div className="rule-score">{rule.score}<small>PTS</small></div><div className="rule-info"><strong>{rule.name}</strong><small>{rule.ruleCode}</small><code>{JSON.stringify(rule.conditionConfig)}</code></div><div className="rule-right"><Status value={rule.enabled ? 'ENABLED' : 'DISABLED'} /><button className="text-button" onClick={() => void toggleRule(rule)} disabled={!selectedIsDraft}>{rule.enabled ? 'Disable' : 'Enable'}</button></div></div>)}</div>}</section><section className="panel add-rule-panel"><div className="panel-heading"><div><h3>Add a risk rule</h3><p>{selectedIsDraft ? 'Rule creation is available for this draft.' : 'Select a DRAFT version to create or edit its rules.'}</p></div></div><form onSubmit={createRule} className="rule-form"><div className="form-row"><label>Rule code<input value={ruleCode} onChange={(e) => setRuleCode(e.target.value.toUpperCase().replace(/[^A-Z0-9_]/g, '_'))} placeholder="HIGH_VELOCITY" required maxLength={64} /></label><label>Rule name<input value={ruleName} onChange={(e) => setRuleName(e.target.value)} placeholder="High transaction velocity" required /></label><label className="score-input">Score<input type="number" min="0" max="100" value={ruleScore} onChange={(e) => setRuleScore(e.target.value)} required /></label></div><label>Condition configuration <textarea rows={5} value={condition} onChange={(e) => setCondition(e.target.value)} spellCheck={false} /></label><div className="form-hint">Velocity rule example: <code>{'{ "field": "customerTransactionCount", "operator": "GT", "value": 3, "windowSeconds": 3600 }'}</code></div><button className="primary-button" type="submit" disabled={!selectedIsDraft || creating}><Plus size={15} />Create rule</button></form></section></div></div>
  </>
}

function Replays({ api, notify }: { api: ApiClient; notify: (type: 'error' | 'success', message: string) => void }) {
  const [runs, setRuns] = useState<ReplayRun[]>([])
  const [ruleSets, setRuleSets] = useState<RuleSet[]>([])
  const [ruleSetId, setRuleSetId] = useState('')
  const [from, setFrom] = useState('2026-01-01T00:00')
  const [through, setThrough] = useState('2026-12-31T23:59')
  const [loading, setLoading] = useState(false)
  const [creating, setCreating] = useState(false)
  const [selected, setSelected] = useState<ReplayRun | null>(null)
  const [results, setResults] = useState<AnyRecord[]>([])
  const [resultTotal, setResultTotal] = useState(0)
  const [error, setError] = useState('')
  const load = useCallback(async () => { setLoading(true); setError(''); try { const [r, s] = await Promise.all([api.get<unknown>('/api/v1/admin/replays?page=0&size=100&sort=createdAt,desc'), api.get<unknown>('/api/v1/admin/risk-rule-sets?page=0&size=100&sort=versionNumber,desc')]); setRuns(asPage<ReplayRun>(r).content); const versions = asPage<RuleSet>(s).content; setRuleSets(versions); const eligible = versions.filter((item) => item.status === 'PUBLISHED'); if (!ruleSetId) setRuleSetId(eligible[0]?.ruleSetVersionId || '') } catch (e) { setError(e instanceof Error ? e.message : 'Could not load replay data') } finally { setLoading(false) } }, [api, ruleSetId])
  useEffect(() => { void load() }, [load])
  const create = async (event: FormEvent) => { event.preventDefault(); if (!ruleSetId) return; setCreating(true); try { const value = await api.post<ReplayRun>('/api/v1/admin/replays', { ruleSetVersionId: ruleSetId, fromOccurredAt: new Date(from).toISOString(), throughOccurredAt: new Date(through).toISOString() }); notify('success', 'Historical replay completed.'); await load(); await openRun(value) } catch (e) { notify('error', e instanceof Error ? e.message : 'Replay request failed') } finally { setCreating(false) } }
  const openRun = async (run: ReplayRun) => { setSelected(run); setResults([]); setResultTotal(0); try { const value = await api.get<unknown>(`/api/v1/admin/replays/${run.replayRunId}/results?page=0&size=100&sort=evaluatedAt,desc`); const page = asPage<AnyRecord>(value); setResults(page.content); setResultTotal(page.totalElements) } catch (e) { notify('error', e instanceof Error ? e.message : 'Could not load replay results') } }
  return <><SectionTitle eyebrow="MODEL VALIDATION / REPLAY LAB" title="Historical replay" description="Evaluate historical transactions against a published policy version without replacing original live decisions." action={<button className="secondary-button" onClick={() => void load()} disabled={loading}><RefreshCw size={15} className={loading ? 'spin' : ''} />Refresh runs</button>} />
    {error && <div className="inline-warning"><AlertCircle size={15} />{error}</div>}
    <div className="replay-layout"><section className="panel replay-create"><div className="panel-heading"><div><h3>Configure replay</h3><p>Choose a published rule set and transaction period.</p></div><div className="replay-icon"><FileClock size={19} /></div></div><form onSubmit={create} className="replay-form"><label>Published rule-set version<select value={ruleSetId} onChange={(e) => setRuleSetId(e.target.value)} required><option value="">Select a published version</option>{ruleSets.filter((item) => item.status === 'PUBLISHED').map((item) => <option key={item.ruleSetVersionId} value={item.ruleSetVersionId}>Version {item.versionNumber} · {item.status}</option>)}</select></label><div className="form-row"><label>From transaction time<input type="datetime-local" value={from} onChange={(e) => setFrom(e.target.value)} required /></label><label>Through transaction time<input type="datetime-local" value={through} onChange={(e) => setThrough(e.target.value)} required /></label></div><div className="inline-info"><ShieldCheck size={15} /><span>Replay runs and their results are stored independently from live risk decisions.</span></div><button className="primary-button" disabled={!ruleSetId || creating}>{creating ? <RefreshCw size={15} className="spin" /> : <Activity size={15} />}Start historical replay</button></form></section><section className="panel replay-history"><div className="panel-heading"><div><h3>Replay runs</h3><p>Previously submitted analysis batches</p></div><span className="count-badge">{runs.length}</span></div>{loading ? <LoadingLine /> : runs.length === 0 ? <EmptyState title="No replay runs yet" description="Create a replay to see historical decision comparisons." /> : <div className="replay-list">{runs.map((run) => <button key={run.replayRunId} className={classNames('replay-row', selected?.replayRunId === run.replayRunId && 'selected')} onClick={() => void openRun(run)}><div className="replay-row-icon"><FileClock size={17} /></div><div className="replay-row-main"><strong>{run.replayRunId.slice(0, 16)}…</strong><small>{formatDate(run.createdAt)} · {run.transactionsScanned} transactions</small></div><div className="replay-row-right"><Status value={run.status} /><ChevronRight size={15} /></div></button>)}</div>}</section></div>
    {selected && <section className="panel replay-results"><div className="panel-heading"><div><h3>Replay results</h3><p>{selected.replayRunId}</p></div><div className="result-pills"><span className="pass-pill">PASS {selected.passCount}</span><span className="review-pill">REVIEW {selected.reviewCount}</span><span className="block-pill">BLOCK {selected.blockCount}</span></div></div><div className="metric-grid compact-grid"><MetricCard label="Scanned" value={selected.transactionsScanned} helper="Transactions included in run" icon={Activity} /><MetricCard label="Passed" value={selected.passCount} helper="Replay outcomes" icon={CheckCircle2} tone="green" /><MetricCard label="Review" value={selected.reviewCount} helper="Replay outcomes" icon={ShieldAlert} tone="amber" /><MetricCard label="Blocked" value={selected.blockCount} helper="Replay outcomes" icon={Shield} tone="rose" /></div>{results.length === 0 ? <EmptyState title="No result rows loaded" description="The selected replay has no result rows on the current page, or results have not completed." /> : <div className="table-wrap"><table><thead><tr><th>TRANSACTION</th><th>ORIGINAL</th><th>REPLAY</th><th>ORIGINAL DECISION</th><th>EVALUATED</th></tr></thead><tbody>{results.map((item, index) => <tr key={String(item.replayResultId || index)}><td>{text(item.transactionId)}</td><td>{text(item.originalRiskScore)} · {text(item.originalOutcome)}</td><td><b>{text(item.replayRiskScore)}</b> · <Status value={text(item.replayOutcome)} /></td><td>{text(item.originalRiskDecisionId)}</td><td>{formatDate(text(item.evaluatedAt, ''))}</td></tr>)}</tbody></table></div>}<div className="bottom-meta"><span>{resultTotal} replay results reported by API</span><span>Original live decisions are read-only in replay.</span></div></section>}
  </>
}
