import { useEffect, useRef, useState, type FormEvent } from 'react'
import { Link, useParams } from 'react-router'
import { ApiError } from '../../api'
import { roleNames } from '../account/accountApi'
import { formatRubles, taskStatusLabel } from '../tasks/tasksApi'
import { TermsEditor } from './TermsEditor'
import {
  agreementError, extraTerms, getAgreement, listAgreements, proposeTerms, refuseAgreement, setAcceptance,
  type Agreement, type AgreementList, type TermsVersion,
} from './agreementsApi'

const timestamp = new Intl.DateTimeFormat('ru-RU', { dateStyle: 'medium', timeStyle: 'short' })
const date = (value: string) => timestamp.format(new Date(value))

export function AgreementPage() {
  const { id } = useParams()
  return id ? <AgreementPageContent key={id} taskId={id} /> : null
}

function AgreementPageContent({ taskId }: { taskId: string }) {
  const [list, setList] = useState<AgreementList>()
  const [selected, setSelected] = useState<number>()
  const [error, setError] = useState('')
  const [reload, setReload] = useState(0)

  useEffect(() => {
    const controller = new AbortController()
    listAgreements(taskId, controller.signal).then((value) => {
      if (!controller.signal.aborted) {
        setList(value)
        setError('')
      }
    }).catch((failure: unknown) => {
      if (!controller.signal.aborted) setError(agreementError(failure, 'Не удалось загрузить список согласований.'))
    })
    return () => controller.abort()
  }, [taskId, reload])

  const attempt = list?.attempts.find((row) => row.id === selected) ?? list?.attempts[0]

  return (
    <main className="workspace workspace-narrow agreements-page">
      <Link to={`/tasks/${taskId}`}>К задаче</Link>
      <header className="agreement-heading">
        <h1>Условия заказа</h1>
        {list?.taskTitle && <p>{list.taskTitle}</p>}
      </header>
      {error && (
        <div>
          <p className="error-message" role="alert">{error}</p>
          <button type="button" className="secondary" onClick={() => setReload((value) => value + 1)}>Повторить</button>
        </div>
      )}
      {!error && !list && <p role="status">Загружаем условия…</p>}
      {list && list.attempts.length > 1 && (
        <div className="field-layout agreement-attempt-picker">
          <label htmlFor="agreement-attempt">Попытка согласования</label>
          <select id="agreement-attempt" value={attempt?.id} onChange={(event) => setSelected(Number(event.target.value))}>
            {list.attempts.map((row) => (
              <option key={row.id} value={row.id}>
                {row.archivedAt ? 'Архив' : 'Текущая'} · {row.freelancerName} · {date(row.createdAt)}
              </option>
            ))}
          </select>
        </div>
      )}
      {attempt && <AgreementPanel key={attempt.id} taskId={taskId} id={attempt.id} onRefresh={() => setReload((value) => value + 1)} />}
    </main>
  )
}

function AgreementPanel({ taskId, id, onRefresh }: { taskId: string; id: number; onRefresh: () => void }) {
  const [agreement, setAgreement] = useState<Agreement>()
  const [loadError, setLoadError] = useState('')
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')
  const [editing, setEditing] = useState(false)
  const [confirming, setConfirming] = useState<number>()
  const [refusal, setRefusal] = useState<{ version: number; reason: string }>()
  const [pending, setPending] = useState(false)
  const [reload, setReload] = useState(0)
  const saving = useRef(false)
  const detailRequest = useRef<AbortController | null>(null)

  useEffect(() => {
    const controller = new AbortController()
    detailRequest.current = controller
    getAgreement(taskId, id, controller.signal).then((value) => {
      if (!controller.signal.aborted) {
        setAgreement(value)
        setLoadError('')
      }
    }).catch((failure: unknown) => {
      if (!controller.signal.aborted) setLoadError(agreementError(failure, 'Не удалось загрузить условия.'))
    })
    return () => controller.abort()
  }, [taskId, id, reload])

  async function mutate(action: () => Promise<void>, success: string, afterSuccess?: () => void) {
    if (saving.current) return
    saving.current = true
    detailRequest.current?.abort()
    setPending(true)
    setError('')
    setNotice('')
    try {
      await action()
      afterSuccess?.()
      setNotice(success)
      onRefresh()
      try {
        setAgreement(await getAgreement(taskId, id, new AbortController().signal))
        setLoadError('')
      } catch (failure) {
        setLoadError(agreementError(failure, 'Действие сохранено. Нажмите «Обновить», чтобы загрузить условия.'))
      }
    } catch (failure) {
      setError(agreementError(failure, 'Не удалось выполнить действие. Обновите условия и попробуйте ещё раз.'))
      if (failure instanceof ApiError && failure.status === 409) {
        setConfirming(undefined)
        setReload((value) => value + 1)
        onRefresh()
      }
    } finally {
      saving.current = false
      setPending(false)
    }
  }

  if (!agreement) {
    return loadError ? (
      <div>
        <p className="error-message" role="alert">{loadError}</p>
        <button type="button" className="secondary" onClick={() => setReload((value) => value + 1)}>Повторить</button>
      </div>
    ) : <p role="status">Загружаем версии…</p>
  }

  const latest = agreement.versions[0]
  const accepted = agreement.versions.find((version) => version.id === agreement.acceptedVersionId)
  const archive = agreement.attempt.archivedAt
  const canEdit = !archive && !agreement.cancellationPending &&
    (agreement.taskStatus === 'AGREEMENT' || agreement.taskStatus === 'IN_PROGRESS')
  const beforeStart = canEdit && agreement.taskStatus === 'AGREEMENT'
  const ownAcceptance = agreement.myRole === 'CUSTOMER' ? latest.customerAcceptedAt : latest.freelancerAcceptedAt
  const complete = Boolean(latest.terms.scope?.trim() && latest.terms.acceptanceCriteria?.trim() &&
    latest.terms.durationDays && latest.terms.durationDays <= 3650)

  function submitRefusal(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (!refusal || refusal.version !== latest.id || !refusal.reason.trim()) return
    void mutate(() => refuseAgreement(taskId, id, refusal.version, refusal.reason.trim()),
      'Отказ сохранён. Задача возвращена в поиск.', () => setRefusal(undefined))
  }

  return (
    <>
      <div className="agreement-toolbar">
        <p className="field-note">
          {archive ? 'Согласование закрыто' : taskStatusLabel[agreement.taskStatus]} · {agreement.attempt.freelancerName}
        </p>
        <button type="button" className="secondary" disabled={pending} onClick={() => {
          setReload((value) => value + 1)
          onRefresh()
        }}>Обновить</button>
      </div>
      {error && !(canEdit && editing) && !(beforeStart && refusal) && <p role="alert" className="error-message">{error}</p>}
      {loadError && <p role="alert" className="error-message">{loadError}</p>}
      {notice && <p role="status" className="notice">{notice}</p>}
      {agreement.cancellationPending && <p className="notice">
        <Link to={`/tasks/${taskId}/result#cancellation`}>Открыт запрос отмены</Link>. Пока он открыт, условия сохраняются без изменений.
      </p>}
      {archive && <p className="notice">
        {agreement.archivedBy && roleNames[agreement.archivedBy]} отказался от согласования · {date(archive)}
        <br /><span className="task-description">{agreement.archiveReason}</span>
      </p>}
      {agreement.startedAt && (
        <p className="notice">
          Работа началась {date(agreement.startedAt)}.
          {agreement.dueAt && <> Срок по действующим условиям — {date(agreement.dueAt)}.</>}
        </p>
      )}
      {accepted && accepted.id !== latest.id && (
        <section className="agreement-section">
          <h2>Действуют условия версии {accepted.number}</h2>
          <p>Они применяются, пока обе стороны не подтвердят новую версию.</p>
          <details className="agreement-extra">
            <summary>Посмотреть действующие условия</summary>
            <TermsSnapshot version={accepted} />
          </details>
        </section>
      )}
      <section className="agreement-section">
        <h2>{archive ? `Последняя версия (${latest.number})`
          : `${accepted?.id === latest.id ? 'Действующие условия' : 'Условия на согласовании'} · версия ${latest.number}`}</h2>
        {latest.number === 1 && !accepted && <p className="field-note">Черновик подготовлен из задачи и отклика. Проверьте и дополните условия.</p>}
        <TermsSnapshot version={latest} waiting={canEdit && accepted?.id !== latest.id} />
        {canEdit && (
          <>
            {accepted?.id !== latest.id && !complete && <p className="field-note">Чтобы подтвердить условия, заполните объём работ, срок и критерии приёмки.</p>}
            {agreement.startedAt && accepted?.id !== latest.id && (
              <p className="field-note">Срок новой версии будет рассчитан от первоначального начала работы — {date(agreement.startedAt)}.</p>
            )}
            {confirming === latest.id && (
              <div className="notice">
                <p>Подтвердите версию {latest.number}. {beforeStart
                  ? 'Работа начнётся после подтверждения обеими сторонами.'
                  : 'Эта версия вступит в силу после подтверждения обеими сторонами.'}</p>
                <div className="form-actions">
                  <button type="button" disabled={pending} onClick={() => void mutate(
                    () => setAcceptance(taskId, id, latest.id, true), 'Подтверждение сохранено.', () => setConfirming(undefined),
                  )}>Подтвердить условия</button>
                  <button type="button" className="secondary" disabled={pending} onClick={() => setConfirming(undefined)}>Отмена</button>
                </div>
              </div>
            )}
            {!editing && !refusal && confirming !== latest.id && (
              <div className="form-actions">
                {accepted?.id !== latest.id && !ownAcceptance && complete &&
                  <button type="button" disabled={pending} onClick={() => setConfirming(latest.id)}>Подтвердить версию {latest.number}</button>}
                {beforeStart && ownAcceptance && <button type="button" className="secondary" disabled={pending} onClick={() => void mutate(
                  () => setAcceptance(taskId, id, latest.id, false), 'Подтверждение отозвано.',
                )}>Отозвать подтверждение</button>}
                <button type="button" className="secondary" disabled={pending} onClick={() => setEditing(true)}>Предложить новую версию</button>
                {beforeStart && <button type="button" className="text-button" disabled={pending}
                  onClick={() => setRefusal({ version: latest.id, reason: '' })}>Отказаться до начала</button>}
              </div>
            )}
          </>
        )}
      </section>
      {editing && canEdit && <TermsEditor current={latest} pending={pending} error={error}
        onCancel={() => { setEditing(false); setError('') }}
        onSubmit={(basis, terms) => mutate(() => proposeTerms(taskId, id, basis, terms),
          'Новая версия сохранена. Её должны подтвердить обе стороны.', () => setEditing(false))} />}
      {refusal && beforeStart && (
        <form className="field-layout editor-form agreement-editor" onSubmit={submitRefusal}>
          <h2>Отказ до начала работы</h2>
          <p>Эта попытка останется в истории. Задача вернётся в поиск, а выбранный отклик будет закрыт.</p>
          {refusal.version !== latest.id && <p className="field-note">Появилась новая версия. Закройте форму и проверьте условия перед отказом.</p>}
          <label htmlFor="agreement-refusal">Причина отказа</label>
          <textarea id="agreement-refusal" rows={4} maxLength={3000} required readOnly={pending}
            value={refusal.reason} onChange={(event) => setRefusal({ ...refusal, reason: event.target.value })} />
          {error && <p role="alert" className="error-message">{error}</p>}
          <div className="form-actions">
            <button type="submit" disabled={pending || refusal.version !== latest.id || !refusal.reason.trim()}>Подтвердить отказ</button>
            <button type="button" className="secondary" disabled={pending} onClick={() => setRefusal(undefined)}>Отмена</button>
          </div>
        </form>
      )}
      {agreement.versions.length > 1 && (
        <section className="agreement-section">
          <h2>История версий</h2>
          {agreement.versions.slice(1).map((version) => (
            <details className="agreement-extra" key={version.id}>
              <summary>Версия {version.number} · {date(version.createdAt)}</summary>
              <TermsSnapshot version={version} />
            </details>
          ))}
        </section>
      )}
      <p className="field-note">Расчёты стороны организуют вне платформы.</p>
    </>
  )
}

function TermsSnapshot({ version, waiting = false }: { version: TermsVersion; waiting?: boolean }) {
  const { terms } = version
  const rows = [
    { label: 'Объём работ и результат', value: terms.scope || 'Нужно заполнить' },
    { label: terms.pricingType === 'HOURLY' ? 'Почасовая ставка' : 'Фиксированная цена',
      value: formatRubles(terms.price) + (terms.pricingType === 'HOURLY' ? '/час' : ' за работу') },
    { label: 'Срок от начала работы', value: terms.durationDays ? `${terms.durationDays} дн.` : 'Нужно заполнить' },
    { label: 'Критерии приёмки', value: terms.acceptanceCriteria || 'Нужно заполнить' },
    ...(terms.estimatedHours ? [{ label: 'Оценка часов', value: String(terms.estimatedHours) }] : []),
    ...(terms.hourLimit ? [{ label: 'Лимит часов', value: String(terms.hourLimit) }] : []),
    ...extraTerms.flatMap(({ key, label }) => terms[key] ? [{ label, value: terms[key] }] : []),
  ]
  const missing = waiting ? 'ожидается подтверждение' : 'подтверждения нет'
  return (
    <>
      <p className="field-note">{version.number === 1 ? 'Исходный черновик' : roleNames[version.author]} · {date(version.createdAt)}</p>
      <dl className="agreement-terms">
        {rows.map(({ label, value }) => (
          <div key={label}>
            <dt>{label}</dt>
            <dd>{value}</dd>
          </div>
        ))}
      </dl>
      <ul className="agreement-confirmations">
        <li>Заказчик — {version.customerAcceptedAt ? `подтвердил ${date(version.customerAcceptedAt)}` : missing}</li>
        <li>Исполнитель — {version.freelancerAcceptedAt ? `подтвердил ${date(version.freelancerAcceptedAt)}` : missing}</li>
      </ul>
    </>
  )
}
