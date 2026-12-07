import { useState, type FormEvent } from 'react'
import { Link } from 'react-router'
import { eventDate, type OrderWorkflow } from '../orders/ordersApi'
import type { RunOrderAction } from '../orders/ResultPanel'
import { reportLink } from '../reports/reportsApi'
import { publishReview } from './reviewsApi'

export function OrderReviewPanel({ taskId, workflow, pending, run }: {
  taskId: string
  workflow: OrderWorkflow
  pending: boolean
  run: RunOrderAction
}) {
  const [rating, setRating] = useState('')
  const [comment, setComment] = useState('')
  const [confirming, setConfirming] = useState(false)
  const saved = workflow.review

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (pending || !rating || !comment.trim()) return
    if (!confirming) {
      setConfirming(true)
      return
    }
    await run(() => publishReview(taskId, Number(rating), comment.trim()), 'Отзыв опубликован.')
  }

  return (
    <section className="order-section" id="review">
      <h2>Отзыв о работе</h2>
      {saved ? (
        <div className="order-record">
          <p><strong>{saved.review.rating} из 5</strong> · {eventDate(saved.review.createdAt)}</p>
          {!saved.visible && <p className="field-note">Отзыв скрыт оператором и больше не учитывается в рейтинге.</p>}
          <p className="task-description">{saved.review.comment}</p>
          <Link to={reportLink('REVIEW', saved.review.id)}>Пожаловаться на отзыв</Link>
        </div>
      ) : workflow.myRole === 'CUSTOMER' ? (
        <form className="field-layout editor-form" onSubmit={(event) => void submit(event)} aria-busy={pending}>
          <p>Оценка и текст появятся в профиле исполнителя с подписью «Заказчик на платформе». После публикации изменить отзыв нельзя.</p>
          <label htmlFor="review-rating">Оценка</label>
          <select id="review-rating" value={rating} required disabled={pending || confirming} onChange={(event) => setRating(event.target.value)}>
            <option value="">Выберите оценку</option>
            {[5, 4, 3, 2, 1].map((value) => <option key={value} value={value}>{value} из 5</option>)}
          </select>
          <label htmlFor="review-comment">Текст отзыва</label>
          <textarea id="review-comment" rows={4} value={comment} maxLength={2000}
            aria-describedby="review-hint" required readOnly={pending || confirming} onChange={(event) => setComment(event.target.value)} />
          <p id="review-hint" className="field-note">Не включайте личные данные, закрытые материалы заказа и детали переписки.</p>
          {confirming && <p className="notice">Опубликовать отзыв с оценкой {rating} из 5?</p>}
          <div className="form-actions">
            <button type="submit" disabled={pending || !rating || !comment.trim()}>
              {pending ? 'Сохраняем…' : confirming ? 'Подтвердить публикацию' : 'Опубликовать отзыв'}
            </button>
            {confirming && <button type="button" className="secondary" disabled={pending} onClick={() => setConfirming(false)}>Вернуться к тексту</button>}
          </div>
        </form>
      ) : <p className="empty-state">Заказчик пока не оставил отзыв.</p>}
    </section>
  )
}
