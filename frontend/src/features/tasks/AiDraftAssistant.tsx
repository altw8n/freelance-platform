import { useEffect, useRef, useState } from 'react'
import { ApiError, jsonBody, writeRequest } from '../../api'

type Answer = { question: string; answer: string }

type Props = {
  initialIdea: string
  disabled: boolean
  onApply: (draft: string) => void
}

export function AiDraftAssistant({ initialIdea, disabled, onApply }: Props) {
  const [idea, setIdea] = useState(initialIdea)
  const [answers, setAnswers] = useState<Answer[]>([])
  const [questionsFor, setQuestionsFor] = useState('')
  const [draft, setDraft] = useState('')
  const [pending, setPending] = useState<'questions' | 'draft' | null>(null)
  const [error, setError] = useState('')
  const controller = useRef<AbortController | null>(null)
  useEffect(() => () => controller.current?.abort(), [])

  async function generateQuestions() {
    if (!idea.trim() || pending) return
    controller.current = new AbortController()
    setPending('questions')
    setError('')
    try {
      const response = await writeRequest('/api/ai/task-questions', {
        method: 'POST', ...jsonBody({ idea }), signal: controller.current.signal,
      })
      const data = await response.json() as { questions: string[] }
      setAnswers(data.questions.map((question) => ({ question, answer: '' })))
      setQuestionsFor(idea.trim())
      setDraft('')
    } catch (reason) {
      if (!controller.current.signal.aborted) setError(message(reason))
    } finally {
      setPending(null)
    }
  }

  async function generateDraft() {
    if (pending || answers.length === 0 || questionsFor !== idea.trim()) return
    controller.current = new AbortController()
    setPending('draft')
    setError('')
    try {
      const response = await writeRequest('/api/ai/task-draft', {
        method: 'POST', ...jsonBody({ idea, answers }), signal: controller.current.signal,
      })
      const data = await response.json() as { draft: string }
      setDraft(data.draft)
    } catch (reason) {
      if (!controller.current.signal.aborted) setError(message(reason))
    } finally {
      setPending(null)
    }
  }

  const busy = pending !== null
  return (
    <details className="ai-assistant" onToggle={(event) => {
      if (event.currentTarget.open && !idea.trim() && initialIdea.trim()) setIdea(initialIdea)
    }}>
      <summary>Помочь составить описание с ИИ</summary>
      <div className="ai-assistant-content">
        <p className="field-note">Расскажите об идее, ответьте на вопросы и проверьте черновик перед добавлением. Не вводите пароли и другую закрытую информацию.</p>
        <label htmlFor="ai-idea">Что нужно сделать?</label>
        <textarea id="ai-idea" rows={3} maxLength={4000} value={idea} disabled={disabled || busy}
          placeholder="Например, сайт для записи клиентов в студию" onChange={(event) => setIdea(event.target.value)} />
        <button type="button" className="secondary" disabled={disabled || busy || !idea.trim()}
          onClick={() => void generateQuestions()}>{pending === 'questions' ? 'Готовим вопросы…' : answers.length ? 'Обновить вопросы' : 'Получить вопросы'}</button>
        {answers.length > 0 && <div className="ai-questions">
          <h3>Уточните детали</h3>
          <p className="field-note">Ответьте на те вопросы, на которые знаете ответ. Остальное можно уточнить позже.</p>
          {questionsFor !== idea.trim() && <p className="field-note">Идея изменилась. Обновите вопросы перед созданием нового черновика.</p>}
          {answers.map((item, index) => <div className="field-layout" key={`${index}-${item.question}`}>
            <label htmlFor={`ai-answer-${index}`}>{item.question}</label>
            <textarea id={`ai-answer-${index}`} rows={2} maxLength={1500} value={item.answer} disabled={disabled || busy}
              onChange={(event) => setAnswers((current) => current.map((entry, position) => position === index ? { ...entry, answer: event.target.value } : entry))} />
          </div>)}
          <button type="button" className="secondary" disabled={disabled || busy || questionsFor !== idea.trim()} onClick={() => void generateDraft()}>
            {pending === 'draft' ? 'Готовим черновик…' : draft ? 'Создать ещё раз' : 'Создать черновик'}
          </button>
        </div>}
        {busy && <p className="field-note" role="status">Это может занять несколько минут. Вы можете продолжать заполнять задачу.</p>}
        {error && <p className="error-message" role="alert">{error}</p>}
        {draft && <div className="ai-result">
          <label htmlFor="ai-result">Предложение помощника</label>
          <p className="field-note">Проверьте факты и требования: ИИ может ошибаться. После вставки текст можно редактировать.</p>
          <textarea id="ai-result" rows={10} value={draft} maxLength={20_000} disabled={disabled || busy}
            onChange={(event) => setDraft(event.target.value)} />
          <button type="button" disabled={disabled || busy || !draft.trim()} onClick={() => onApply(draft)}>Вставить в описание</button>
        </div>}
      </div>
    </details>
  )
}

function message(error: unknown): string {
  if (error instanceof ApiError && error.detail) return error.detail
  return 'Не удалось получить ответ помощника. Попробуйте ещё раз или заполните описание самостоятельно.'
}
