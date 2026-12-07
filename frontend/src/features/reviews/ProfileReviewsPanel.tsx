import { useEffect, useState } from 'react'
import { Link } from 'react-router'
import { eventDate } from '../orders/ordersApi'
import { reportLink } from '../reports/reportsApi'
import { getProfileReviews, type ProfileReviews } from './reviewsApi'

const ratingFormat = new Intl.NumberFormat('ru-RU', { maximumFractionDigits: 2 })

export function ProfileReviewsPanel({ id }: { id: string }) {
  const [data, setData] = useState<ProfileReviews>()
  const [before, setBefore] = useState<number>()
  const [attempt, setAttempt] = useState(0)
  const [pending, setPending] = useState(true)
  const [error, setError] = useState(false)

  useEffect(() => {
    const controller = new AbortController()
    getProfileReviews(id, controller.signal, before).then((value) => {
      if (!controller.signal.aborted) {
        setData((previous) => before && previous ? { ...value, items: [...previous.items, ...value.items] } : value)
      }
    }).catch(() => {
      if (!controller.signal.aborted) setError(true)
    }).finally(() => {
      if (!controller.signal.aborted) setPending(false)
    })
    return () => controller.abort()
  }, [id, before, attempt])

  return (
    <section className="task-details-section">
      <h2>Отзывы</h2>
      {pending && !data && <p role="status">Загружаем отзывы…</p>}
      {error && (
        <div>
          <p className="error-message" role="alert">Не удалось загрузить отзывы.</p>
          <button type="button" className="secondary" onClick={() => {
            setPending(true); setError(false); setAttempt((value) => value + 1)
          }}>Повторить</button>
        </div>
      )}
      {data && (data.average === null || data.count === 0 ? <p className="empty-state">Пока нет отзывов.</p> : (
        <>
          <p className="task-budget">{ratingFormat.format(data.average)} из 5 <span className="field-note">· Отзывов: {data.count}</span></p>
          <ul className="order-history">
            {data.items.map((item) => (
              <li key={item.id}>
                <strong>Заказчик на платформе · {item.rating} из 5</strong>
                <p className="field-note">{eventDate(item.createdAt)}</p>
                <p className="task-description">{item.comment}</p>
                <Link to={reportLink('REVIEW', item.id)}>Пожаловаться на отзыв</Link>
              </li>
            ))}
          </ul>
          {data.nextBefore !== null && !error && (
            <button type="button" className="secondary" disabled={pending} onClick={() => {
              setPending(true); setBefore(data.nextBefore ?? undefined)
            }}>{pending ? 'Загружаем…' : 'Показать ещё'}</button>
          )}
        </>
      ))}
    </section>
  )
}
