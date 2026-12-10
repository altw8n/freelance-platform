import { useEffect, useState, type FormEvent } from 'react'
import { Link, useNavigate, useSearchParams } from 'react-router'
import { eventDate } from '../orders/ordersApi'
import {
  categoryLabels, createReport, listReports, reportError, reportStatusLabels, targetLabels,
  type Report, type ReportCategory, type ReportPage, type TargetType,
} from './reportsApi'

export function NewReportPage() {
  const [query] = useSearchParams()
  const navigate = useNavigate()
  const [category, setCategory] = useState('')
  const [description, setDescription] = useState('')
  const [error, setError] = useState('')
  const [pending, setPending] = useState(false)
  const rawType = query.get('type') ?? ''
  const rawId = query.get('id') ?? ''
  const type = Object.hasOwn(targetLabels, rawType) ? rawType as TargetType : undefined
  const targetId = /^[1-9]\d*$/.test(rawId) && Number.isSafeInteger(Number(rawId)) ? Number(rawId) : 0

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (pending || !type || !targetId || !category || !description.trim()) return
    setPending(true)
    setError('')
    try {
      await createReport(type, targetId, category as ReportCategory, description.trim())
      void navigate('/reports/mine', { replace: true, state: { reportSent: true } })
    } catch (failure) {
      setError(reportError(failure, 'Не удалось отправить обращение. Попробуйте ещё раз.'))
    } finally {
      setPending(false)
    }
  }

  return (
    <main className="workspace workspace-narrow reports-new-page">
      <Link to="/reports/mine">Мои обращения</Link>
      <header className="agreement-heading"><h1>Подать обращение</h1></header>
      {type && targetId ? (
        <form className="field-layout editor-form" onSubmit={(event) => void submit(event)} aria-busy={pending}>
          <p>Объект обращения — {targetLabels[type].toLowerCase()}.</p>
          <label htmlFor="report-category">Категория</label>
          <select id="report-category" value={category} required disabled={pending} onChange={(event) => setCategory(event.target.value)}>
            <option value="">Выберите категорию</option>
            {Object.entries(categoryLabels).map(([key, label]) => <option value={key} key={key}>{label}</option>)}
          </select>
          <label htmlFor="report-description">Что произошло</label>
          <textarea id="report-description" rows={6} value={description} maxLength={3000} required
            readOnly={pending} onChange={(event) => setDescription(event.target.value)} />
          {(type === 'CONVERSATION' || type === 'MESSAGE') &&
            <p className="field-note">Оператор сможет открыть небольшой фрагмент этой переписки по обращению.</p>}
          {error && <p className="error-message" role="alert">{error}</p>}
          <div className="form-actions"><button type="submit" disabled={pending || !category || !description.trim()}>
            {pending ? 'Отправляем…' : 'Отправить обращение'}
          </button></div>
        </form>
      ) : <p className="empty-state">Откройте нужную задачу, сообщение, отзыв или профиль и выберите «Пожаловаться».</p>}
    </main>
  )
}

export function ReportsPage({ operator = false, sent = false }: { operator?: boolean; sent?: boolean }) {
  const [search, setSearch] = useSearchParams()
  const query = search.toString()
  function filter(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const form = new FormData(event.currentTarget)
    const next = new URLSearchParams()
    for (const name of ['status', 'category']) {
      const field = String(form.get(name) ?? '')
      if (field) next.set(name, field)
    }
    setSearch(next)
  }

  return (
    <main className={`workspace reports-page${operator ? ' operator-page' : ''}`}>
      <h1>{operator ? 'Обращения пользователей' : 'Мои обращения'}</h1>
      {sent && <p className="notice" role="status">Обращение отправлено.</p>}
      {operator && (
        <form key={query} className="report-filters" onSubmit={filter}>
          <div className="field-layout">
            <label htmlFor="operator-status">Статус</label>
            <select id="operator-status" name="status" defaultValue={search.get('status') ?? ''}>
              <option value="">Все статусы</option>
              {Object.entries(reportStatusLabels).map(([key, label]) => <option value={key} key={key}>{label}</option>)}
            </select>
          </div>
          <div className="field-layout">
            <label htmlFor="operator-category">Категория</label>
            <select id="operator-category" name="category" defaultValue={search.get('category') ?? ''}>
              <option value="">Все категории</option>
              {Object.entries(categoryLabels).map(([key, label]) => <option value={key} key={key}>{label}</option>)}
            </select>
          </div>
          <button type="submit" className="secondary">Применить фильтры</button>
        </form>
      )}
      <ReportResults key={`list:${query}`} operator={operator} query={query} />
    </main>
  )
}

function ReportResults({ operator, query }: { operator: boolean; query: string }) {
  const [data, setData] = useState<ReportPage>()
  const [before, setBefore] = useState<number>()
  const [pending, setPending] = useState(true)
  const [error, setError] = useState('')
  const [attempt, setAttempt] = useState(0)

  useEffect(() => {
    const controller = new AbortController()
    const filters = new URLSearchParams(query)
    if (before) filters.set('before', String(before))
    listReports(operator ? '/api/operator/reports' : '/api/reports/mine', filters, controller.signal).then((value) => {
      if (!controller.signal.aborted) {
        setData((previous) => before && previous ? { ...value, items: [...previous.items, ...value.items] } : value)
      }
    }).catch((failure: unknown) => {
      if (!controller.signal.aborted) setError(reportError(failure, 'Не удалось загрузить список обращений.'))
    }).finally(() => {
      if (!controller.signal.aborted) setPending(false)
    })
    return () => controller.abort()
  }, [operator, query, before, attempt])

  return (
    <section className="order-section">
      {pending && !data && <p role="status">Загружаем обращения…</p>}
      {error && (
        <div>
          <p className="error-message" role="alert">{error}</p>
          <button type="button" className="secondary" onClick={() => {
            setPending(true); setError(''); setAttempt((value) => value + 1)
          }}>Повторить</button>
        </div>
      )}
      {data && (data.items.length === 0 ? <p className="empty-state">{operator ? 'По этим фильтрам обращений нет.' : 'У вас пока нет обращений.'}</p> : (
        <ul className="order-history">
          {data.items.map((report) => <li key={report.id}><ReportEntry report={report} operator={operator} /></li>)}
        </ul>
      ))}
      {data && data.nextBefore !== null && !error && (
        <button type="button" className="secondary" disabled={pending} onClick={() => {
          setPending(true); setBefore(data.nextBefore ?? undefined)
        }}>{pending ? 'Загружаем…' : 'Показать ещё'}</button>
      )}
    </section>
  )
}

function ReportEntry({ report, operator }: { report: Report; operator: boolean }) {
  const title = `№ ${report.id} · ${targetLabels[report.targetType]} · ${categoryLabels[report.category]}`
  return (
    <>
      {operator ? <strong><Link to={`/operator/reports/${report.id}`}>{title}</Link></strong> : <strong>{title}</strong>}
      <p className="field-note">{reportStatusLabels[report.status]} · {eventDate(report.createdAt)}</p>
      {!operator && (
        <details className="agreement-extra">
          <summary>Текст и ответ</summary>
          <p className="task-description">{report.description}</p>
          <p className="task-description">{report.response ? `Ответ оператора. ${report.response}` : 'Ответа пока нет.'}</p>
        </details>
      )}
    </>
  )
}
