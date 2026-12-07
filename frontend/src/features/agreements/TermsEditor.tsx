import { useState, type FormEvent } from 'react'
import { pricingLabels, type PricingType } from '../tasks/tasksApi'
import { extraTerms, type Terms, type TermsVersion } from './agreementsApi'

export function TermsEditor({ current, pending, error, onSubmit, onCancel }: {
  current: TermsVersion
  pending: boolean
  error: string
  onSubmit: (expectedVersionId: number, terms: Terms) => Promise<void>
  onCancel: () => void
}) {
  const [basis, setBasis] = useState(current.id)
  const [initial, setInitial] = useState(current.terms)
  const [pricing, setPricing] = useState(current.terms.pricingType)
  const [formKey, setFormKey] = useState(0)
  const stale = current.id !== basis
  const hourly = pricing === 'HOURLY'

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (pending || stale) return
    const values = new FormData(event.currentTarget)
    const text = (name: string) => String(values.get(name) ?? '').trim() || null
    const number = (name: string) => text(name) === null ? null : Number(text(name))
    await onSubmit(basis, {
      scope: text('scope'),
      pricingType: pricing,
      price: Number(values.get('price')),
      durationDays: number('durationDays'),
      estimatedHours: hourly ? number('estimatedHours') : null,
      hourLimit: hourly ? number('hourLimit') : null,
      acceptanceCriteria: text('acceptanceCriteria'),
      exclusions: text('exclusions'),
      materials: text('materials'),
      additionalExpenses: text('additionalExpenses'),
      revisionPolicy: text('revisionPolicy'),
    })
  }

  return (
    <form className="field-layout editor-form agreement-editor" key={formKey} onSubmit={(event) => void submit(event)} aria-busy={pending}>
      <h2>Предложить новую версию</h2>
      {stale && (
        <div className="notice">
          <p>Появилась версия {current.number}. Сравните её с вашим текстом перед сохранением.</p>
          <div className="form-actions">
            <button type="button" className="secondary" onClick={() => setBasis(current.id)}>Оставить мой текст на основе новой версии</button>
            <button type="button" className="secondary" onClick={() => {
              setBasis(current.id)
              setInitial(current.terms)
              setPricing(current.terms.pricingType)
              setFormKey((value) => value + 1)
            }}>Загрузить новую версию в форму</button>
          </div>
        </div>
      )}
      <label htmlFor="terms-scope">Объём работ и результат</label>
      <textarea id="terms-scope" name="scope" rows={6} maxLength={Math.max(20_000, initial.scope?.length ?? 0)}
        defaultValue={initial.scope ?? ''} required readOnly={pending} />
      <label htmlFor="terms-type">Тип цены</label>
      <select id="terms-type" value={pricing} disabled={pending} onChange={(event) => setPricing(event.target.value as PricingType)}>
        {Object.entries(pricingLabels).map(([key, label]) => <option key={key} value={key}>{label}</option>)}
      </select>
      <div className="agreement-fields">
        <div className="field-layout">
          <label htmlFor="terms-price">{hourly ? 'Ставка, ₽/час' : 'Цена, ₽ за работу'}</label>
          <input id="terms-price" name="price" type="number" min={1} max={2147483647} step={1} defaultValue={initial.price} required readOnly={pending} />
        </div>
        <div className="field-layout">
          <label htmlFor="terms-duration">Срок от начала работы, дней</label>
          <input id="terms-duration" name="durationDays" type="number" min={1} max={3650} step={1} defaultValue={initial.durationDays ?? ''} required readOnly={pending} />
        </div>
      </div>
      <div className="agreement-fields" hidden={!hourly}>
        <div className="field-layout">
          <label htmlFor="terms-estimate">Оценка часов (необязательно)</label>
          <input id="terms-estimate" name="estimatedHours" type="number" min={1} max={2147483647} step={1}
            defaultValue={initial.estimatedHours ?? ''} disabled={!hourly} readOnly={pending} />
        </div>
        <div className="field-layout">
          <label htmlFor="terms-limit">Лимит часов (необязательно)</label>
          <input id="terms-limit" name="hourLimit" type="number" min={1} max={2147483647} step={1}
            defaultValue={initial.hourLimit ?? ''} disabled={!hourly} readOnly={pending} />
        </div>
      </div>
      <label htmlFor="terms-criteria">Критерии приёмки</label>
      <textarea id="terms-criteria" name="acceptanceCriteria" rows={4} maxLength={5000} defaultValue={initial.acceptanceCriteria ?? ''} required readOnly={pending} />
      <details className="agreement-extra">
        <summary>Дополнительные условия</summary>
        <div className="field-layout">
          {extraTerms.map(({ key, label }) => (
            <div className="field-layout" key={key}>
              <label htmlFor={`terms-${key}`}>{label}</label>
              <textarea id={`terms-${key}`} name={key} rows={3} maxLength={5000} defaultValue={initial[key] ?? ''} readOnly={pending} />
            </div>
          ))}
        </div>
      </details>
      {error && !stale && <p role="alert" className="error-message">{error}</p>}
      <div className="form-actions">
        <button type="submit" disabled={pending || stale}>{pending ? 'Сохраняем…' : 'Сохранить версию'}</button>
        <button type="button" className="secondary" disabled={pending} onClick={onCancel}>Отмена</button>
      </div>
    </form>
  )
}
