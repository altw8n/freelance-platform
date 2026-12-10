import { useEffect, useState } from 'react'
import { Link } from 'react-router'
import { ApiError } from '../../api'
import {
  applicationErrorMessage, applicationStateLabel, listMyApplications, proposalDate,
  proposalDuration, proposalPrice, withdrawApplication, type MyApplication,
} from './applicationsApi'
import { taskStatusLabel } from './tasksApi'

export function MyApplicationsPage({ orders }: { orders: boolean }) {
  const [items, setItems] = useState<MyApplication[]>()
  const [attempt, setAttempt] = useState(0)
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')
  const [confirming, setConfirming] = useState<number>()
  const [pending, setPending] = useState(false)

  useEffect(() => {
    const controller = new AbortController()
    listMyApplications(orders, controller.signal).then((value) => {
      if (!controller.signal.aborted) setItems(value)
    }).catch((failure: unknown) => {
      if (!controller.signal.aborted) setError(applicationErrorMessage(failure, 'Не удалось загрузить список.'))
    })
    return () => controller.abort()
  }, [orders, attempt])

  function refresh() {
    setError('')
    setAttempt((current) => current + 1)
  }

  async function withdraw(item: MyApplication) {
    if (pending) return
    setPending(true)
    setError('')
    setNotice('')
    try {
      await withdrawApplication(item.taskId, item.id)
      setItems((current) => current?.map((row) => row.id === item.id
        ? { ...row, state: 'WITHDRAWN', canWithdraw: false }
        : row))
      setConfirming(undefined)
      setNotice('Отклик отозван.')
    } catch (failure) {
      setError(applicationErrorMessage(failure, 'Не удалось отозвать отклик. Попробуйте ещё раз.'))
      if (failure instanceof ApiError && failure.status === 409) {
        setConfirming(undefined)
        setAttempt((current) => current + 1)
      }
    } finally {
      setPending(false)
    }
  }

  return (
    <main className={`workspace my-work-page${orders ? ' my-orders-page' : ' my-applications-page'}`}>
      <div className="page-heading">
        <div><p className="eyebrow">РАБОЧИЙ КАБИНЕТ</p><h1>{orders ? 'Мои заказы' : 'Мои отклики'}</h1><p>{orders ? 'Выбранные задачи и ход работы по ним.' : 'Предложения, отправленные заказчикам.'}</p></div>
        {items && <button className="secondary" type="button" disabled={pending} onClick={refresh}>Обновить</button>}
      </div>
      {notice && <p className="notice page-notice" role="status">{notice}</p>}
      {error && (
        <div className="form-actions">
          <p className="error-message" role="alert">{error}</p>
          {!items && <button className="secondary" type="button" onClick={refresh}>Повторить</button>}
        </div>
      )}
      {!error && !items && <p role="status">Загружаем список…</p>}
      {items?.length === 0 && (
        <p className="empty-state">{orders ? 'У вас пока нет заказов.' : 'У вас пока нет откликов.'}{' '}
          <Link to={orders ? '/applications/mine' : '/tasks'}>{orders ? 'Посмотреть отклики' : 'Перейти в ленту'}</Link>
        </p>
      )}
      {items && items.length > 0 && (
        <ul className="task-list work-list">
          {items.map((item) => (
            <li className="task-item expanded" key={item.id}>
              <h2><Link to={`/tasks/${item.taskId}`}>{item.taskTitle ?? 'Задача'}</Link></h2>
              <p className="field-note">
                {orders ? taskStatusLabel[item.taskStatus] : applicationStateLabel[item.state]} · {proposalDate(item.createdAt)}
              </p>
              <p className="task-budget">{orders && 'Ваше предложение: '}{proposalPrice(item)} · {proposalDuration(item.durationDays)}</p>
              {item.state === 'SELECTED' && item.taskStatus === 'AGREEMENT' && (
                <p>Следующий шаг — согласовать условия с заказчиком.</p>
              )}
              {item.conversationId !== null && <Link to={`/messages/${item.conversationId}`}>Открыть диалог</Link>}
              {item.state === 'SELECTED' && <Link to={`/tasks/${item.taskId}/terms`}>Условия заказа</Link>}
              {orders && <Link to={`/tasks/${item.taskId}/result`}>Результат и история</Link>}
              {!orders && (
                <details className="application-text">
                  <summary>Текст отклика</summary>
                  <p className="task-description">{item.terms}</p>
                </details>
              )}
              {!orders && item.canWithdraw && confirming !== item.id && (
                <button className="secondary" type="button" disabled={pending}
                  onClick={() => { setConfirming(item.id); setError(''); setNotice('') }}>Отозвать отклик</button>
              )}
              {confirming === item.id && (
                <div>
                  <p className="field-note">Отклик останется в истории. Повторно откликнуться на эту задачу нельзя.</p>
                  <div className="form-actions">
                    <button type="button" disabled={pending} onClick={() => void withdraw(item)}>
                      {pending ? 'Отзываем…' : 'Подтвердить отзыв отклика'}
                    </button>
                    <button className="secondary" type="button" disabled={pending} onClick={() => setConfirming(undefined)}>
                      Отмена
                    </button>
                  </div>
                </div>
              )}
            </li>
          ))}
        </ul>
      )}
    </main>
  )
}
