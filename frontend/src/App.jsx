import { useEffect, useMemo, useState } from 'react'
import {
  Activity,
  ArrowLeftRight,
  ArrowRight,
  Banknote,
  CheckCircle2,
  CircleDollarSign,
  CreditCard,
  LayoutDashboard,
  LoaderCircle,
  Menu,
  Plus,
  RefreshCw,
  Search,
  ShieldCheck,
  Sparkles,
  Users,
  WalletCards,
  X,
  XCircle,
} from 'lucide-react'
import {
  createAccount,
  createLedgerTransaction,
  depositMoney,
  getAccounts,
  getFailedEvents,
  getHealth,
  reconcileAccount,
  recoverFailedEvent,
  replayBalance,
  transferMoney,
  withdrawMoney,
} from './api'
import './App.css'

const navItems = [
  { id: 'overview', label: 'Overview', icon: LayoutDashboard },
  { id: 'accounts', label: 'Accounts', icon: Users },
  { id: 'transfer', label: 'Transfers', icon: ArrowLeftRight },
  { id: 'ledger', label: 'Ledger', icon: BookOpenIcon },
  { id: 'recovery', label: 'Recovery', icon: ShieldCheck },
]

function BookOpenIcon(props) {
  return <WalletCards {...props} />
}

function formatCurrency(value) {
  return new Intl.NumberFormat('en-IN', {
    style: 'currency',
    currency: 'INR',
    maximumFractionDigits: 2,
  }).format(Number(value || 0))
}

function formatDate(value) {
  if (!value) return '—'
  return new Intl.DateTimeFormat('en-IN', {
    dateStyle: 'medium',
    timeStyle: 'short',
  }).format(new Date(value))
}

function StatusBadge({ status }) {
  const active = status === 'ACTIVE'
  return (
    <span
      className={`inline-flex items-center gap-1.5 rounded-full px-2.5 py-1 text-xs font-semibold ${
        active
          ? 'bg-emerald-50 text-emerald-700'
          : 'bg-slate-100 text-slate-600'
      }`}
    >
      <span
        className={`h-1.5 w-1.5 rounded-full ${
          active ? 'bg-emerald-500' : 'bg-slate-400'
        }`}
      />
      {status}
    </span>
  )
}

function Toast({ toast, onClose }) {
  if (!toast) return null
  const success = toast.type === 'success'
  return (
    <div
      className={`fixed right-5 top-5 z-50 flex max-w-sm items-start gap-3 rounded-2xl border px-4 py-3 shadow-xl ${
        success
          ? 'border-emerald-100 bg-white text-slate-900'
          : 'border-rose-100 bg-white text-slate-900'
      }`}
      role="status"
    >
      {success ? (
        <CheckCircle2 className="mt-0.5 h-5 w-5 text-emerald-500" />
      ) : (
        <XCircle className="mt-0.5 h-5 w-5 text-rose-500" />
      )}
      <div className="flex-1">
        <p className="text-sm font-semibold">{toast.title}</p>
        {toast.message && (
          <p className="mt-1 text-xs leading-5 text-slate-500">{toast.message}</p>
        )}
      </div>
      <button
        type="button"
        onClick={onClose}
        className="text-slate-400 hover:text-slate-700"
        aria-label="Close notification"
      >
        <X className="h-4 w-4" />
      </button>
    </div>
  )
}

function Sidebar({ activeView, setActiveView, mobileOpen, setMobileOpen }) {
  return (
    <>
      {mobileOpen && (
        <button
          type="button"
          className="fixed inset-0 z-40 bg-slate-950/40 lg:hidden"
          onClick={() => setMobileOpen(false)}
          aria-label="Close menu"
        />
      )}
      <aside
        className={`fixed inset-y-0 left-0 z-50 flex w-72 flex-col bg-slate-950 px-5 py-6 text-white transition-transform duration-300 lg:translate-x-0 ${
          mobileOpen ? 'translate-x-0' : '-translate-x-full'
        }`}
      >
        <div className="flex items-center justify-between px-2">
          <button
            type="button"
            className="flex items-center gap-3"
            onClick={() => setActiveView('overview')}
          >
            <span className="grid h-10 w-10 place-items-center rounded-xl bg-indigo-500 shadow-lg shadow-indigo-950/40">
              <Banknote className="h-5 w-5" />
            </span>
            <span className="text-left">
              <span className="block text-lg font-bold tracking-tight">Bank Core</span>
              <span className="block text-[10px] font-semibold uppercase tracking-[0.22em] text-slate-400">
                Event Banking
              </span>
            </span>
          </button>
          <button
            type="button"
            className="rounded-lg p-2 text-slate-400 hover:bg-white/10 hover:text-white lg:hidden"
            onClick={() => setMobileOpen(false)}
            aria-label="Close menu"
          >
            <X className="h-5 w-5" />
          </button>
        </div>

        <nav className="mt-10 space-y-1.5">
          <p className="mb-3 px-3 text-[10px] font-bold uppercase tracking-[0.22em] text-slate-500">
            Workspace
          </p>
          {navItems.map((item) => {
            const Icon = item.icon
            const active = activeView === item.id
            return (
              <button
                type="button"
                key={item.id}
                onClick={() => {
                  setActiveView(item.id)
                  setMobileOpen(false)
                }}
                className={`flex w-full items-center gap-3 rounded-xl px-3 py-3 text-sm font-medium transition ${
                  active
                    ? 'bg-indigo-500 text-white shadow-lg shadow-indigo-950/30'
                    : 'text-slate-400 hover:bg-white/5 hover:text-white'
                }`}
              >
                <Icon className="h-5 w-5" />
                {item.label}
              </button>
            )
          })}
        </nav>

        <div className="mt-auto rounded-2xl border border-white/10 bg-white/5 p-4">
          <div className="flex items-center gap-2 text-xs font-semibold text-emerald-300">
            <span className="h-2 w-2 rounded-full bg-emerald-400" />
            Spring Boot API
          </div>
          <p className="mt-2 text-xs leading-5 text-slate-400">
            Connected through the Vite development proxy.
          </p>
        </div>
      </aside>
    </>
  )
}

function Header({ apiStatus, setMobileOpen, onRefresh, loading }) {
  return (
    <header className="flex h-20 items-center justify-between border-b border-slate-200/70 bg-white/80 px-5 backdrop-blur-xl sm:px-8 lg:px-10">
      <div className="flex items-center gap-3">
        <button
          type="button"
          onClick={() => setMobileOpen(true)}
          className="rounded-xl border border-slate-200 p-2.5 text-slate-600 lg:hidden"
          aria-label="Open menu"
        >
          <Menu className="h-5 w-5" />
        </button>
        <div>
          <p className="text-xs font-semibold uppercase tracking-[0.18em] text-indigo-600">
            Banking workspace
          </p>
          <p className="mt-1 text-sm text-slate-500">Event-sourced operations console</p>
        </div>
      </div>
      <div className="flex items-center gap-3">
        <div
          className={`hidden items-center gap-2 rounded-full border px-3 py-2 text-xs font-semibold sm:flex ${
            apiStatus === 'online'
              ? 'border-emerald-100 bg-emerald-50 text-emerald-700'
              : apiStatus === 'offline'
                ? 'border-rose-100 bg-rose-50 text-rose-700'
                : 'border-amber-100 bg-amber-50 text-amber-700'
          }`}
        >
          <span
            className={`h-2 w-2 rounded-full ${
              apiStatus === 'online'
                ? 'bg-emerald-500'
                : apiStatus === 'offline'
                  ? 'bg-rose-500'
                  : 'bg-amber-500'
            }`}
          />
          {apiStatus === 'online'
            ? 'Backend online'
            : apiStatus === 'offline'
              ? 'Backend offline'
              : 'Checking backend'}
        </div>
        <button
          type="button"
          onClick={onRefresh}
          disabled={loading}
          className="rounded-xl border border-slate-200 bg-white p-2.5 text-slate-600 shadow-sm hover:border-indigo-200 hover:text-indigo-600 disabled:opacity-50"
          aria-label="Refresh accounts"
        >
          <RefreshCw className={`h-4 w-4 ${loading ? 'animate-spin' : ''}`} />
        </button>
      </div>
    </header>
  )
}

function StatCard({ label, value, icon: Icon, tone, detail }) {
  const tones = {
    indigo: 'bg-indigo-50 text-indigo-600',
    emerald: 'bg-emerald-50 text-emerald-600',
    amber: 'bg-amber-50 text-amber-600',
    violet: 'bg-violet-50 text-violet-600',
  }
  return (
    <div className="rounded-2xl border border-slate-200/80 bg-white p-5 shadow-sm">
      <div className="flex items-start justify-between">
        <div>
          <p className="text-sm font-medium text-slate-500">{label}</p>
          <p className="mt-3 text-2xl font-bold tracking-tight text-slate-950">{value}</p>
        </div>
        <span className={`grid h-11 w-11 place-items-center rounded-xl ${tones[tone]}`}>
          <Icon className="h-5 w-5" />
        </span>
      </div>
      <p className="mt-3 text-xs text-slate-400">{detail}</p>
    </div>
  )
}

function Overview({ accounts, apiStatus, setView, onCreate }) {
  const totalBalance = accounts.reduce(
    (sum, account) => sum + Number(account.balance || 0),
    0,
  )
  const activeAccounts = accounts.filter((account) => account.status === 'ACTIVE').length

  return (
    <div className="space-y-8">
      <div className="relative overflow-hidden rounded-3xl bg-slate-950 px-6 py-8 text-white shadow-xl shadow-slate-950/10 sm:px-9">
        <div className="absolute -right-16 -top-20 h-64 w-64 rounded-full bg-indigo-500/20 blur-3xl" />
        <div className="relative flex flex-col justify-between gap-6 lg:flex-row lg:items-end">
          <div>
            <div className="flex items-center gap-2 text-xs font-bold uppercase tracking-[0.2em] text-indigo-300">
              <Sparkles className="h-4 w-4" />
              Live banking console
            </div>
            <h1 className="mt-4 max-w-2xl text-3xl font-bold tracking-tight sm:text-4xl">
              Your bank operations, in one clear view.
            </h1>
            <p className="mt-3 max-w-xl text-sm leading-6 text-slate-400">
              Create accounts, move money, reconcile balances, and inspect event
              recovery—all connected to your Spring Boot backend.
            </p>
          </div>
          <button
            type="button"
            onClick={onCreate}
            className="inline-flex items-center justify-center gap-2 rounded-xl bg-indigo-500 px-5 py-3 text-sm font-semibold text-white shadow-lg shadow-indigo-950/30 hover:bg-indigo-400"
          >
            <Plus className="h-4 w-4" />
            Create account
          </button>
        </div>
      </div>

      <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-4">
        <StatCard
          label="Total accounts"
          value={accounts.length}
          icon={Users}
          tone="indigo"
          detail="Accounts returned by the backend"
        />
        <StatCard
          label="Total balance"
          value={formatCurrency(totalBalance)}
          icon={CircleDollarSign}
          tone="emerald"
          detail="Sum of all account balances"
        />
        <StatCard
          label="Active accounts"
          value={activeAccounts}
          icon={Activity}
          tone="amber"
          detail="Ready for account operations"
        />
        <StatCard
          label="API connection"
          value={apiStatus === 'online' ? 'Live' : apiStatus === 'offline' ? 'Offline' : 'Checking'}
          icon={ShieldCheck}
          tone="violet"
          detail="Vite proxy target: localhost:8080"
        />
      </div>

      <div className="grid gap-6 xl:grid-cols-[1.35fr_0.65fr]">
        <section className="rounded-2xl border border-slate-200/80 bg-white p-5 shadow-sm">
          <div className="flex items-center justify-between">
            <div>
              <h2 className="text-lg font-bold text-slate-950">Recent accounts</h2>
              <p className="mt-1 text-xs text-slate-400">Latest accounts from the read model</p>
            </div>
            <button
              type="button"
              onClick={() => setView('accounts')}
              className="inline-flex items-center gap-1 text-xs font-semibold text-indigo-600 hover:text-indigo-800"
            >
              View all <ArrowRight className="h-3.5 w-3.5" />
            </button>
          </div>
          <div className="mt-5 space-y-3">
            {accounts.slice(0, 5).map((account) => (
              <div
                key={account.id}
                className="flex items-center justify-between rounded-xl border border-slate-100 p-3"
              >
                <div className="flex items-center gap-3">
                  <span className="grid h-10 w-10 place-items-center rounded-xl bg-slate-100 text-slate-600">
                    <CreditCard className="h-5 w-5" />
                  </span>
                  <div>
                    <p className="text-sm font-semibold text-slate-900">
                      {account.accountHolderName}
                    </p>
                    <p className="mt-0.5 text-xs text-slate-400">{account.accountNumber}</p>
                  </div>
                </div>
                <div className="text-right">
                  <p className="text-sm font-bold text-slate-900">
                    {formatCurrency(account.balance)}
                  </p>
                  <StatusBadge status={account.status} />
                </div>
              </div>
            ))}
            {!accounts.length && (
              <div className="rounded-xl border border-dashed border-slate-200 py-10 text-center text-sm text-slate-400">
                No accounts yet. Create one to get started.
              </div>
            )}
          </div>
        </section>

        <section className="rounded-2xl border border-slate-200/80 bg-white p-5 shadow-sm">
          <h2 className="text-lg font-bold text-slate-950">Quick actions</h2>
          <p className="mt-1 text-xs text-slate-400">Common banking operations</p>
          <div className="mt-5 grid gap-3">
            {[
              { label: 'Create account', detail: 'Add a new customer account', view: 'accounts', icon: Plus },
              { label: 'Transfer money', detail: 'Move funds between accounts', view: 'transfer', icon: ArrowLeftRight },
              { label: 'Record ledger', detail: 'Create a double-entry transaction', view: 'ledger', icon: WalletCards },
            ].map((action) => {
              const Icon = action.icon
              return (
                <button
                  type="button"
                  key={action.label}
                  onClick={() => setView(action.view)}
                  className="flex items-center gap-3 rounded-xl border border-slate-100 p-3 text-left hover:border-indigo-200 hover:bg-indigo-50/30"
                >
                  <span className="grid h-10 w-10 place-items-center rounded-xl bg-indigo-50 text-indigo-600">
                    <Icon className="h-5 w-5" />
                  </span>
                  <span className="flex-1">
                    <span className="block text-sm font-semibold text-slate-900">{action.label}</span>
                    <span className="mt-0.5 block text-xs text-slate-400">{action.detail}</span>
                  </span>
                  <ArrowRight className="h-4 w-4 text-slate-300" />
                </button>
              )
            })}
          </div>
        </section>
      </div>
    </div>
  )
}

function AccountsView({
  accounts,
  loading,
  onCreate,
  onMoney,
  onDetails,
  onReconcile,
  onReplay,
}) {
  const [query, setQuery] = useState('')
  const filtered = useMemo(() => {
    const search = query.toLowerCase()
    return accounts.filter(
      (account) =>
        account.accountHolderName?.toLowerCase().includes(search) ||
        account.accountNumber?.toLowerCase().includes(search),
    )
  }, [accounts, query])

  return (
    <section className="space-y-5">
      <div className="flex flex-col justify-between gap-4 sm:flex-row sm:items-end">
        <div>
          <h1 className="text-2xl font-bold text-slate-950">Accounts</h1>
          <p className="mt-1 text-sm text-slate-500">
            Manage customer accounts and inspect event-sourced balances.
          </p>
        </div>
        <button
          type="button"
          onClick={onCreate}
          className="inline-flex items-center justify-center gap-2 rounded-xl bg-indigo-600 px-4 py-2.5 text-sm font-semibold text-white hover:bg-indigo-700"
        >
          <Plus className="h-4 w-4" />
          New account
        </button>
      </div>

      <div className="rounded-2xl border border-slate-200/80 bg-white shadow-sm">
        <div className="flex flex-col gap-3 border-b border-slate-100 p-5 sm:flex-row sm:items-center sm:justify-between">
          <div className="relative w-full sm:max-w-sm">
            <Search className="absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400" />
            <input
              value={query}
              onChange={(event) => setQuery(event.target.value)}
              placeholder="Search account or number"
              className="w-full rounded-xl border border-slate-200 py-2.5 pl-9 pr-3 text-sm outline-none focus:border-indigo-400 focus:ring-4 focus:ring-indigo-50"
            />
          </div>
          <p className="text-xs text-slate-400">{filtered.length} account(s)</p>
        </div>
        <div className="overflow-x-auto">
          <table className="w-full min-w-[820px] text-left">
            <thead>
              <tr className="border-b border-slate-100 text-xs uppercase tracking-[0.12em] text-slate-400">
                <th className="px-5 py-4 font-semibold">Account holder</th>
                <th className="px-5 py-4 font-semibold">Type</th>
                <th className="px-5 py-4 font-semibold">Balance</th>
                <th className="px-5 py-4 font-semibold">Status</th>
                <th className="px-5 py-4 font-semibold">Actions</th>
              </tr>
            </thead>
            <tbody>
              {filtered.map((account) => (
                <tr key={account.id} className="border-b border-slate-100 last:border-0 hover:bg-slate-50/70">
                  <td className="px-5 py-4">
                    <p className="text-sm font-semibold text-slate-900">{account.accountHolderName}</p>
                    <p className="mt-1 text-xs text-slate-400">{account.accountNumber}</p>
                  </td>
                  <td className="px-5 py-4 text-sm text-slate-600">{account.accountType}</td>
                  <td className="px-5 py-4 text-sm font-bold text-slate-900">
                    {formatCurrency(account.balance)}
                  </td>
                  <td className="px-5 py-4">
                    <StatusBadge status={account.status} />
                  </td>
                  <td className="px-5 py-4">
                    <div className="flex flex-wrap gap-2">
                      <button
                        type="button"
                        onClick={() => onMoney(account, 'deposit')}
                        className="rounded-lg bg-emerald-50 px-2.5 py-1.5 text-xs font-semibold text-emerald-700 hover:bg-emerald-100"
                      >
                        Deposit
                      </button>
                      <button
                        type="button"
                        onClick={() => onMoney(account, 'withdraw')}
                        className="rounded-lg bg-rose-50 px-2.5 py-1.5 text-xs font-semibold text-rose-700 hover:bg-rose-100"
                      >
                        Withdraw
                      </button>
                      <button
                        type="button"
                        onClick={() => onDetails(account)}
                        className="rounded-lg bg-slate-100 px-2.5 py-1.5 text-xs font-semibold text-slate-600 hover:bg-slate-200"
                      >
                        Details
                      </button>
                      <button
                        type="button"
                        onClick={() => onReconcile(account)}
                        className="rounded-lg bg-indigo-50 px-2.5 py-1.5 text-xs font-semibold text-indigo-700 hover:bg-indigo-100"
                      >
                        Reconcile
                      </button>
                      <button
                        type="button"
                        onClick={() => onReplay(account)}
                        className="rounded-lg bg-violet-50 px-2.5 py-1.5 text-xs font-semibold text-violet-700 hover:bg-violet-100"
                      >
                        Replay
                      </button>
                    </div>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
          {!filtered.length && (
            <div className="px-5 py-14 text-center">
              {loading ? (
                <LoaderCircle className="mx-auto h-6 w-6 animate-spin text-indigo-500" />
              ) : (
                <p className="text-sm text-slate-400">No accounts match your search.</p>
              )}
            </div>
          )}
        </div>
      </div>
    </section>
  )
}

function Field({ label, children }) {
  return (
    <label className="block">
      <span className="mb-2 block text-xs font-semibold uppercase tracking-[0.12em] text-slate-500">
        {label}
      </span>
      {children}
    </label>
  )
}

function inputClass() {
  return 'w-full rounded-xl border border-slate-200 bg-white px-3.5 py-3 text-sm text-slate-900 outline-none transition focus:border-indigo-400 focus:ring-4 focus:ring-indigo-50'
}

function CreateAccountModal({ onClose, onSubmit, busy }) {
  const [name, setName] = useState('')
  const [type, setType] = useState('SAVINGS')
  return (
    <Modal title="Create account" subtitle="Add a new customer account" onClose={onClose}>
      <form
        onSubmit={(event) => {
          event.preventDefault()
          onSubmit({ accountHolderName: name, accountType: type })
        }}
        className="space-y-5"
      >
        <Field label="Account holder">
          <input
            required
            maxLength={100}
            value={name}
            onChange={(event) => setName(event.target.value)}
            className={inputClass()}
            placeholder="Customer name"
          />
        </Field>
        <Field label="Account type">
          <select value={type} onChange={(event) => setType(event.target.value)} className={inputClass()}>
            <option value="SAVINGS">Savings</option>
            <option value="CURRENT">Current</option>
          </select>
        </Field>
        <SubmitButton busy={busy} label="Create account" />
      </form>
    </Modal>
  )
}

function MoneyModal({ account, action, onClose, onSubmit, busy }) {
  const [amount, setAmount] = useState('')
  const deposit = action === 'deposit'
  return (
    <Modal
      title={deposit ? 'Deposit money' : 'Withdraw money'}
      subtitle={`${account.accountHolderName} · ${account.accountNumber}`}
      onClose={onClose}
    >
      <form
        onSubmit={(event) => {
          event.preventDefault()
          onSubmit({ accountId: account.id, amount, action })
        }}
        className="space-y-5"
      >
        <div className="rounded-xl bg-slate-50 p-4">
          <p className="text-xs text-slate-400">Current balance</p>
          <p className="mt-1 text-xl font-bold text-slate-950">{formatCurrency(account.balance)}</p>
        </div>
        <Field label="Amount">
          <input
            required
            type="number"
            min="0.01"
            step="0.01"
            value={amount}
            onChange={(event) => setAmount(event.target.value)}
            className={inputClass()}
            placeholder="0.00"
          />
        </Field>
        <SubmitButton busy={busy} label={deposit ? 'Deposit funds' : 'Withdraw funds'} />
      </form>
    </Modal>
  )
}

function Modal({ title, subtitle, onClose, children }) {
  return (
    <div className="fixed inset-0 z-[60] grid place-items-center bg-slate-950/50 p-4 backdrop-blur-sm">
      <div className="w-full max-w-md rounded-2xl bg-white p-6 shadow-2xl">
        <div className="mb-6 flex items-start justify-between">
          <div>
            <h2 className="text-xl font-bold text-slate-950">{title}</h2>
            <p className="mt-1 text-sm text-slate-400">{subtitle}</p>
          </div>
          <button
            type="button"
            onClick={onClose}
            className="rounded-lg p-2 text-slate-400 hover:bg-slate-100 hover:text-slate-700"
            aria-label="Close"
          >
            <X className="h-5 w-5" />
          </button>
        </div>
        {children}
      </div>
    </div>
  )
}

function SubmitButton({ busy, label }) {
  return (
    <button
      type="submit"
      disabled={busy}
      className="inline-flex w-full items-center justify-center gap-2 rounded-xl bg-indigo-600 px-4 py-3 text-sm font-semibold text-white hover:bg-indigo-700 disabled:cursor-not-allowed disabled:opacity-60"
    >
      {busy && <LoaderCircle className="h-4 w-4 animate-spin" />}
      {label}
    </button>
  )
}

function TransferView({ accounts, onSubmit, busy }) {
  const [senderAccountId, setSenderAccountId] = useState('')
  const [receiverAccountId, setReceiverAccountId] = useState('')
  const [amount, setAmount] = useState('')
  const [idempotencyKey, setIdempotencyKey] = useState('')

  return (
    <section className="mx-auto max-w-3xl space-y-5">
      <div>
        <h1 className="text-2xl font-bold text-slate-950">Transfer money</h1>
        <p className="mt-1 text-sm text-slate-500">
          Move funds safely with an idempotency key.
        </p>
      </div>
      <div className="rounded-2xl border border-slate-200/80 bg-white p-6 shadow-sm">
        <form
          onSubmit={(event) => {
            event.preventDefault()
            onSubmit({
              senderAccountId,
              receiverAccountId,
              amount,
              idempotencyKey,
            })
          }}
          className="space-y-5"
        >
          <div className="grid gap-5 sm:grid-cols-2">
            <Field label="Sender account">
              <select
                required
                value={senderAccountId}
                onChange={(event) => setSenderAccountId(event.target.value)}
                className={inputClass()}
              >
                <option value="">Select sender</option>
                {accounts.map((account) => (
                  <option key={account.id} value={account.id}>
                    {account.accountHolderName} · {account.accountNumber}
                  </option>
                ))}
              </select>
            </Field>
            <Field label="Receiver account">
              <select
                required
                value={receiverAccountId}
                onChange={(event) => setReceiverAccountId(event.target.value)}
                className={inputClass()}
              >
                <option value="">Select receiver</option>
                {accounts
                  .filter((account) => account.id !== senderAccountId)
                  .map((account) => (
                    <option key={account.id} value={account.id}>
                      {account.accountHolderName} · {account.accountNumber}
                    </option>
                  ))}
              </select>
            </Field>
          </div>
          <Field label="Amount">
            <input
              required
              type="number"
              min="0.01"
              step="0.01"
              value={amount}
              onChange={(event) => setAmount(event.target.value)}
              className={inputClass()}
              placeholder="0.00"
            />
          </Field>
          <Field label="Idempotency key">
            <input
              required
              value={idempotencyKey}
              onChange={(event) => setIdempotencyKey(event.target.value)}
              className={inputClass()}
              placeholder="transfer-001"
            />
          </Field>
          <div className="rounded-xl border border-indigo-100 bg-indigo-50/60 p-4 text-xs leading-5 text-indigo-800">
            The same idempotency key will not execute the transfer twice.
          </div>
          <SubmitButton busy={busy} label="Transfer funds" />
        </form>
      </div>
    </section>
  )
}

function LedgerView({ onSubmit, busy }) {
  const [form, setForm] = useState({
    description: '',
    debitAccountCode: 'CASH_ASSET',
    creditAccountCode: 'CUSTOMER_DEPOSITS',
    debitAmount: '',
    creditAmount: '',
  })
  const set = (key, value) => setForm((current) => ({ ...current, [key]: value }))
  return (
    <section className="mx-auto max-w-3xl space-y-5">
      <div>
        <h1 className="text-2xl font-bold text-slate-950">Ledger transaction</h1>
        <p className="mt-1 text-sm text-slate-500">
          Record a balanced double-entry financial transaction.
        </p>
      </div>
      <div className="rounded-2xl border border-slate-200/80 bg-white p-6 shadow-sm">
        <form
          onSubmit={(event) => {
            event.preventDefault()
            onSubmit(form)
          }}
          className="space-y-5"
        >
          <Field label="Description">
            <input
              required
              value={form.description}
              onChange={(event) => set('description', event.target.value)}
              className={inputClass()}
              placeholder="Cash deposit"
            />
          </Field>
          <div className="grid gap-5 sm:grid-cols-2">
            <Field label="Debit account code">
              <input
                required
                value={form.debitAccountCode}
                onChange={(event) => set('debitAccountCode', event.target.value)}
                className={inputClass()}
              />
            </Field>
            <Field label="Credit account code">
              <input
                required
                value={form.creditAccountCode}
                onChange={(event) => set('creditAccountCode', event.target.value)}
                className={inputClass()}
              />
            </Field>
          </div>
          <div className="grid gap-5 sm:grid-cols-2">
            <Field label="Debit amount">
              <input
                required
                type="number"
                min="0.01"
                step="0.01"
                value={form.debitAmount}
                onChange={(event) => set('debitAmount', event.target.value)}
                className={inputClass()}
              />
            </Field>
            <Field label="Credit amount">
              <input
                required
                type="number"
                min="0.01"
                step="0.01"
                value={form.creditAmount}
                onChange={(event) => set('creditAmount', event.target.value)}
                className={inputClass()}
              />
            </Field>
          </div>
          <SubmitButton busy={busy} label="Record transaction" />
        </form>
      </div>
    </section>
  )
}

function RecoveryView({ events, loading, onRefresh, onRecover, busyId }) {
  return (
    <section className="space-y-5">
      <div className="flex flex-col justify-between gap-4 sm:flex-row sm:items-end">
        <div>
          <h1 className="text-2xl font-bold text-slate-950">Failed event recovery</h1>
          <p className="mt-1 text-sm text-slate-500">
            Inspect and recover failed events from the local Spring profile.
          </p>
        </div>
        <button
          type="button"
          onClick={onRefresh}
          disabled={loading}
          className="inline-flex items-center justify-center gap-2 rounded-xl border border-slate-200 bg-white px-4 py-2.5 text-sm font-semibold text-slate-700 hover:border-indigo-200"
        >
          <RefreshCw className={`h-4 w-4 ${loading ? 'animate-spin' : ''}`} />
          Refresh
        </button>
      </div>
      <div className="rounded-2xl border border-slate-200/80 bg-white shadow-sm">
        {events.map((event) => (
          <div
            key={event.id}
            className="flex flex-col gap-4 border-b border-slate-100 p-5 last:border-0 sm:flex-row sm:items-center"
          >
            <span className="grid h-11 w-11 shrink-0 place-items-center rounded-xl bg-rose-50 text-rose-600">
              <XCircle className="h-5 w-5" />
            </span>
            <div className="flex-1">
              <p className="text-sm font-semibold text-slate-900">{event.topic}</p>
              <p className="mt-1 text-xs text-slate-400">
                Account {event.accountId} · Version {event.eventVersion}
              </p>
              <p className="mt-1 text-xs text-slate-400">
                Failed {formatDate(event.failedAt)} · Attempts {event.recoveryAttempts}
              </p>
            </div>
            <span className="rounded-full bg-slate-100 px-3 py-1 text-xs font-semibold text-slate-600">
              {event.status}
            </span>
            <button
              type="button"
              onClick={() => onRecover(event.id)}
              disabled={busyId === event.id}
              className="inline-flex items-center justify-center gap-2 rounded-xl bg-indigo-600 px-4 py-2 text-xs font-semibold text-white hover:bg-indigo-700 disabled:opacity-50"
            >
              {busyId === event.id && <LoaderCircle className="h-3.5 w-3.5 animate-spin" />}
              Recover
            </button>
          </div>
        ))}
        {!events.length && (
          <div className="px-5 py-16 text-center">
            {loading ? (
              <LoaderCircle className="mx-auto h-6 w-6 animate-spin text-indigo-500" />
            ) : (
              <div>
                <CheckCircle2 className="mx-auto h-8 w-8 text-emerald-500" />
                <p className="mt-3 text-sm font-semibold text-slate-700">No failed events found</p>
                <p className="mt-1 text-xs text-slate-400">
                  This endpoint is available when the backend uses the local profile.
                </p>
              </div>
            )}
          </div>
        )}
      </div>
    </section>
  )
}

function App() {
  const [activeView, setActiveView] = useState('overview')
  const [mobileOpen, setMobileOpen] = useState(false)
  const [accounts, setAccounts] = useState([])
  const [apiStatus, setApiStatus] = useState('checking')
  const [loadingAccounts, setLoadingAccounts] = useState(false)
  const [busy, setBusy] = useState(false)
  const [toast, setToast] = useState(null)
  const [modal, setModal] = useState(null)
  const [accountDetails, setAccountDetails] = useState(null)
  const [failedEvents, setFailedEvents] = useState([])
  const [loadingEvents, setLoadingEvents] = useState(false)
  const [busyEventId, setBusyEventId] = useState(null)

  const notify = (type, title, message) => {
    setToast({ type, title, message })
    window.setTimeout(() => setToast(null), 4500)
  }

  const refreshAccounts = async ({ silent = false } = {}) => {
    setLoadingAccounts(true)
    try {
      const data = await getAccounts()
      setAccounts(data)
      setApiStatus('online')
      if (!silent) notify('success', 'Accounts refreshed', `${data.length} account(s) loaded.`)
    } catch (error) {
      setApiStatus('offline')
      if (!silent) notify('error', 'Backend unavailable', error.message)
    } finally {
      setLoadingAccounts(false)
    }
  }

  const checkHealth = async () => {
    try {
      await getHealth()
      setApiStatus('online')
    } catch {
      setApiStatus('offline')
    }
  }

  const refreshEvents = async () => {
    setLoadingEvents(true)
    try {
      const page = await getFailedEvents()
      setFailedEvents(page.content || [])
    } catch (error) {
      setFailedEvents([])
      notify('error', 'Recovery endpoint unavailable', error.message)
    } finally {
      setLoadingEvents(false)
    }
  }

  useEffect(() => {
    refreshAccounts({ silent: true })
    checkHealth()
  }, [])

  useEffect(() => {
    if (activeView === 'recovery') refreshEvents()
  }, [activeView])

  const handleCreateAccount = async (payload) => {
    setBusy(true)
    try {
      await createAccount(payload)
      setModal(null)
      notify('success', 'Account created', 'The account is now available in the read model.')
      await refreshAccounts({ silent: true })
    } catch (error) {
      notify('error', 'Account creation failed', error.message)
    } finally {
      setBusy(false)
    }
  }

  const handleMoney = async ({ accountId, amount, action }) => {
    setBusy(true)
    try {
      if (action === 'deposit') await depositMoney(accountId, amount)
      else await withdrawMoney(accountId, amount)
      setModal(null)
      notify('success', action === 'deposit' ? 'Deposit complete' : 'Withdrawal complete')
      await refreshAccounts({ silent: true })
    } catch (error) {
      notify('error', 'Operation failed', error.message)
    } finally {
      setBusy(false)
    }
  }

  const handleTransfer = async (payload) => {
    setBusy(true)
    try {
      await transferMoney(payload)
      notify('success', 'Transfer complete', 'Funds moved between the selected accounts.')
      await refreshAccounts({ silent: true })
    } catch (error) {
      notify('error', 'Transfer failed', error.message)
    } finally {
      setBusy(false)
    }
  }

  const handleLedger = async (payload) => {
    setBusy(true)
    try {
      const result = await createLedgerTransaction(payload)
      notify('success', 'Ledger transaction recorded', result.id)
    } catch (error) {
      notify('error', 'Ledger transaction failed', error.message)
    } finally {
      setBusy(false)
    }
  }

  const handleDetails = async (account) => {
    setAccountDetails({ loading: true, account })
    try {
      const details = await getAccounts().then((items) =>
        items.find((item) => item.id === account.id),
      )
      setAccountDetails({ loading: false, account: details || account })
    } catch (error) {
      setAccountDetails(null)
      notify('error', 'Could not load details', error.message)
    }
  }

  const handleReconcile = async (account) => {
    try {
      const result = await reconcileAccount(account.id)
      notify(
        result.reconciled ? 'success' : 'error',
        result.reconciled ? 'Balances reconciled' : 'Balance mismatch',
        `Actual ${formatCurrency(result.actualBalance)} · Replay ${formatCurrency(result.replayBalance)}`,
      )
    } catch (error) {
      notify('error', 'Reconciliation failed', error.message)
    }
  }

  const handleReplay = async (account) => {
    try {
      const balance = await replayBalance(account.id)
      notify('success', 'Replay balance', formatCurrency(balance))
    } catch (error) {
      notify('error', 'Replay failed', error.message)
    }
  }

  const handleRecover = async (id) => {
    setBusyEventId(id)
    try {
      await recoverFailedEvent(id)
      notify('success', 'Recovery requested', 'The failed event was accepted for recovery.')
      await refreshEvents()
    } catch (error) {
      notify('error', 'Recovery failed', error.message)
    } finally {
      setBusyEventId(null)
    }
  }

  return (
    <div className="min-h-screen bg-[#f5f7fb] text-slate-900">
      <Sidebar
        activeView={activeView}
        setActiveView={setActiveView}
        mobileOpen={mobileOpen}
        setMobileOpen={setMobileOpen}
      />
      <div className="lg:pl-72">
        <Header
          apiStatus={apiStatus}
          setMobileOpen={setMobileOpen}
          onRefresh={() => refreshAccounts()}
          loading={loadingAccounts}
        />
        <main className="p-5 sm:p-8 lg:p-10">
          <div className="mx-auto max-w-[1500px]">
            {activeView === 'overview' && (
              <Overview
                accounts={accounts}
                apiStatus={apiStatus}
                setView={setActiveView}
                onCreate={() => setModal({ type: 'create' })}
              />
            )}
            {activeView === 'accounts' && (
              <AccountsView
                accounts={accounts}
                loading={loadingAccounts}
                onCreate={() => setModal({ type: 'create' })}
                onMoney={(account, action) => setModal({ type: 'money', account, action })}
                onDetails={handleDetails}
                onReconcile={handleReconcile}
                onReplay={handleReplay}
              />
            )}
            {activeView === 'transfer' && (
              <TransferView accounts={accounts} onSubmit={handleTransfer} busy={busy} />
            )}
            {activeView === 'ledger' && (
              <LedgerView onSubmit={handleLedger} busy={busy} />
            )}
            {activeView === 'recovery' && (
              <RecoveryView
                events={failedEvents}
                loading={loadingEvents}
                onRefresh={refreshEvents}
                onRecover={handleRecover}
                busyId={busyEventId}
              />
            )}
          </div>
        </main>
      </div>

      {modal?.type === 'create' && (
        <CreateAccountModal
          onClose={() => setModal(null)}
          onSubmit={handleCreateAccount}
          busy={busy}
        />
      )}
      {modal?.type === 'money' && (
        <MoneyModal
          account={modal.account}
          action={modal.action}
          onClose={() => setModal(null)}
          onSubmit={handleMoney}
          busy={busy}
        />
      )}
      {accountDetails && (
        <Modal
          title="Account details"
          subtitle={accountDetails.account.accountNumber}
          onClose={() => setAccountDetails(null)}
        >
          {accountDetails.loading ? (
            <LoaderCircle className="mx-auto h-6 w-6 animate-spin text-indigo-500" />
          ) : (
            <div className="space-y-3">
              {[
                ['Holder', accountDetails.account.accountHolderName],
                ['Type', accountDetails.account.accountType],
                ['Status', accountDetails.account.status],
                ['Balance', formatCurrency(accountDetails.account.balance)],
                ['Created', formatDate(accountDetails.account.createdAt)],
              ].map(([label, value]) => (
                <div key={label} className="flex items-center justify-between rounded-xl bg-slate-50 px-4 py-3">
                  <span className="text-xs font-semibold uppercase tracking-[0.12em] text-slate-400">{label}</span>
                  <span className="text-sm font-semibold text-slate-800">{value}</span>
                </div>
              ))}
            </div>
          )}
        </Modal>
      )}
      <Toast toast={toast} onClose={() => setToast(null)} />
    </div>
  )
}

export default App
