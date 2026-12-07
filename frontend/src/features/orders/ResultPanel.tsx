import { useState, type FormEvent } from 'react'
import { Link } from 'react-router'
import { eventDate, reviewResult, submitResult, type OrderWorkflow, type ReviewDecision, type Submission } from './ordersApi'
import { useRequestKey } from './useRequestKey'

export type RunOrderAction = (action: () => Promise<void>, success: string) => Promise<boolean>

export function ResultPanel({ taskId, workflow, pending, blocked, run }: {
  taskId: string
  workflow: OrderWorkflow
  pending: boolean
  blocked: boolean
  run: RunOrderAction
}) {
  const [description, setDescription] = useState('')
  const [resultUrl, setResultUrl] = useState('')
  const [review, setReview] = useState<{ id: number; decision: ReviewDecision; reason: string }>()
  const requestKey = useRequestKey()
  const latest = workflow.submissions[0]
  const canSubmit = workflow.myRole === 'FREELANCER' && workflow.taskStatus === 'IN_PROGRESS'
  const canReview = workflow.myRole === 'CUSTOMER' && workflow.taskStatus === 'REVIEW' && latest && !latest.review
  const revisions = latest?.review?.decision === 'CHANGES_REQUESTED' && workflow.taskStatus === 'IN_PROGRESS'

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (pending || blocked || workflow.acceptedTermsVersionId === null || !description.trim()) return
    const content = {
      expectedTermsVersionId: workflow.acceptedTermsVersionId,
      expectedPreviousSubmissionId: latest?.id ?? null,
      description: description.trim(),
      resultUrl: resultUrl.trim() || null,
    }
    const key = requestKey(content)
    if (await run(() => submitResult(taskId, { ...content, clientRequestId: key }), 'Результат отправлен на проверку.')) {
      setDescription('')
      setResultUrl('')
    }
  }

  async function decide(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (!review || blocked || pending || review.id !== latest?.id) return
    const accepted = review.decision === 'ACCEPTED'
    if (await run(
      () => reviewResult(taskId, review.id, review.decision, accepted ? null : review.reason.trim()),
      accepted ? 'Работа принята.' : 'Запрос на исправления сохранён.',
    )) setReview(undefined)
  }

  return (
    <section className="order-section" id="result">
      <h2>Результат</h2>
      {revisions && <p className="notice" role="status">Запрошены исправления</p>}
      {workflow.taskStatus === 'REVIEW' && (
        <p>{workflow.myRole === 'CUSTOMER'
          ? 'Проверьте результат по согласованным критериям и примите работу или запросите исправления.'
          : 'Результат на проверке у заказчика. По вопросам сдачи можно написать в диалоге.'}</p>
      )}
      {workflow.taskStatus === 'COMPLETED' && <p>Заказчик принял работу.</p>}
      {latest && <SubmissionDetails submission={latest} taskId={taskId} />}
      {!latest && !canSubmit && <p className="empty-state">Результат пока не сдан.</p>}
      {canSubmit && (
        <form className="field-layout editor-form order-editor" onSubmit={(event) => void submit(event)} aria-busy={pending}>
          <h3>{revisions ? 'Повторная сдача' : 'Сдача работы'}</h3>
          <p className="field-note">
            Результат будет связан с <Link to={`/tasks/${taskId}/terms`}>действующей версией {workflow.acceptedTermsVersionNumber}</Link>.
            {workflow.hasPendingTerms && ' Предложенные изменения ещё согласуются.'}
          </p>
          <label htmlFor="result-description">Описание результата</label>
          <textarea id="result-description" value={description} rows={5} maxLength={5000} required
            readOnly={pending || blocked} onChange={(event) => setDescription(event.target.value)} />
          <label htmlFor="result-url">Ссылка на результат (необязательно)</label>
          <input id="result-url" type="url" maxLength={2048} placeholder="https://" value={resultUrl}
            readOnly={pending || blocked} onChange={(event) => setResultUrl(event.target.value)} />
          <div className="form-actions">
            <button type="submit" disabled={pending || blocked || !description.trim()}>
              {pending ? 'Подождите…' : 'Сдать результат'}
            </button>
          </div>
        </form>
      )}
      {canReview && review?.id !== latest.id && (
        <div className="form-actions">
          <button type="button" disabled={pending || blocked}
            onClick={() => setReview({ id: latest.id, decision: 'ACCEPTED', reason: '' })}>Принять работу</button>
          <button type="button" className="secondary" disabled={pending || blocked}
            onClick={() => setReview({ id: latest.id, decision: 'CHANGES_REQUESTED', reason: '' })}>Запросить исправления</button>
        </div>
      )}
      {canReview && review?.id === latest.id && (
        <form className="field-layout editor-form order-editor" onSubmit={(event) => void decide(event)} aria-busy={pending}>
          {review.decision === 'ACCEPTED' ? (
            <p>Приёмка подтверждает результат и завершает заказ. Расчёты стороны организуют вне платформы.</p>
          ) : (
            <>
              <label htmlFor="review-reason">Что нужно исправить</label>
              <p className="field-note">Опишите несоответствие действующим условиям. Для изменения объёма работ предложите новую версию условий после возврата в работу.</p>
              <textarea id="review-reason" value={review.reason} rows={4} maxLength={3000} required readOnly={pending || blocked}
                onChange={(event) => setReview({ ...review, reason: event.target.value })} />
            </>
          )}
          <div className="form-actions">
            <button type="submit" disabled={pending || blocked || (review.decision === 'CHANGES_REQUESTED' && !review.reason.trim())}>
              {review.decision === 'ACCEPTED' ? 'Подтвердить приёмку' : 'Вернуть на исправление'}
            </button>
            <button type="button" className="secondary" disabled={pending} onClick={() => setReview(undefined)}>Назад</button>
          </div>
        </form>
      )}
      {workflow.submissions.length > 1 && (
        <details className="agreement-extra">
          <summary>Предыдущие сдачи</summary>
          {workflow.submissions.slice(1).map((submission) => (
            <SubmissionDetails key={submission.id} submission={submission} taskId={taskId} />
          ))}
        </details>
      )}
    </section>
  )
}

function SubmissionDetails({ submission, taskId }: { submission: Submission; taskId: string }) {
  return (
    <div className="order-record">
      <p className="field-note">
        Сдано {eventDate(submission.createdAt)} · <Link to={`/tasks/${taskId}/terms`}>версия условий {submission.termsVersionNumber}</Link>
      </p>
      <p className="task-description">{submission.description}</p>
      {submission.resultUrl && <a href={submission.resultUrl} target="_blank" rel="noopener noreferrer">Открыть ссылку на результат</a>}
      {submission.review && (
        <div className="order-review">
          <p className="field-note">{eventDate(submission.review.createdAt)} · {submission.review.decision === 'ACCEPTED' ? 'Принято' : 'Запрошены исправления'}</p>
          {submission.review.reason && <p className="task-description">{submission.review.reason}</p>}
        </div>
      )}
    </div>
  )
}
