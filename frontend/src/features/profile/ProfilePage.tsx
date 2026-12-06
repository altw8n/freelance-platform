import { useEffect, useState, type FormEvent } from 'react'
import { loadProfile, profileErrorMessage, saveProfile, type ProfileFields } from './profileApi'

type ProfileLoad =
  | { status: 'loading' }
  | { status: 'ready'; fields: ProfileFields }
  | { status: 'error'; message: string }

const textFields: readonly TextField[] = [
  { name: 'firstName', label: 'Имя', maxLength: 100, autoComplete: 'given-name', required: true },
  { name: 'lastName', label: 'Фамилия', maxLength: 100, autoComplete: 'family-name', required: true },
  { name: 'middleName', label: 'Отчество (необязательно)', maxLength: 100, autoComplete: 'additional-name' },
  { name: 'university', label: 'Вуз (необязательно)', maxLength: 255 },
  { name: 'githubUrl', label: 'GitHub (необязательно)', maxLength: 255, type: 'url' },
]

export function ProfilePage() {
  const [profile, setProfile] = useState<ProfileLoad>({ status: 'loading' })
  const [attempt, setAttempt] = useState(0)

  useEffect(() => {
    const controller = new AbortController()
    loadProfile(controller.signal).then((fields) => {
      if (!controller.signal.aborted) setProfile({ status: 'ready', fields })
    }).catch((error: unknown) => {
      if (!controller.signal.aborted) {
        setProfile({ status: 'error', message: profileErrorMessage(error, 'Не удалось загрузить профиль.') })
      }
    })
    return () => controller.abort()
  }, [attempt])

  return (
    <main className="workspace workspace-narrow">
      <h1>Мой профиль</h1>
      {profile.status === 'ready' && <ProfileForm initialFields={profile.fields} />}
      {profile.status === 'loading' && <p role="status">Загружаем профиль…</p>}
      {profile.status === 'error' && (
        <div>
          <p className="error-message" role="alert">{profile.message}</p>
          <button type="button" className="secondary" onClick={() => {
            setProfile({ status: 'loading' })
            setAttempt(attempt + 1)
          }}>Повторить</button>
        </div>
      )}
    </main>
  )
}

function ProfileForm({ initialFields }: { initialFields: ProfileFields }) {
  const [fields, setFields] = useState(initialFields)
  const [pending, setPending] = useState(false)
  const [saved, setSaved] = useState(false)
  const [errorMessage, setErrorMessage] = useState('')

  function updateField(name: keyof ProfileFields, value: string) {
    setFields((current) => ({ ...current, [name]: value }))
    setSaved(false)
    setErrorMessage('')
  }

  async function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (pending) return
    if (!fields.firstName.trim() || !fields.lastName.trim()) {
      setErrorMessage('Укажите имя и фамилию.')
      return
    }

    setPending(true)
    setSaved(false)
    setErrorMessage('')
    try {
      setFields(await saveProfile(fields))
      setSaved(true)
    } catch (error) {
      setErrorMessage(profileErrorMessage(error, 'Не удалось сохранить профиль. Попробуйте ещё раз.'))
    } finally {
      setPending(false)
    }
  }

  return (
    <form className="field-layout editor-form" onSubmit={(event) => void handleSubmit(event)} aria-busy={pending}>
      {textFields.map((field) => (
        <ProfileTextField key={field.name} field={field} value={fields[field.name]} disabled={pending}
          onChange={(value) => updateField(field.name, value)} />
      ))}
      <label htmlFor="profile-about">О себе (необязательно)</label>
      <textarea id="profile-about" rows={5} maxLength={2000} value={fields.about}
        disabled={pending} onChange={(event) => updateField('about', event.target.value)} />
      {saved && <p className="notice" role="status">Профиль сохранён.</p>}
      {errorMessage && <p className="error-message" role="alert">{errorMessage}</p>}
      <div className="form-actions">
        <button type="submit" disabled={pending}>
          {pending ? 'Сохраняем…' : 'Сохранить профиль'}
        </button>
      </div>
    </form>
  )
}

type TextField = {
  name: keyof ProfileFields
  label: string
  maxLength: number
  autoComplete?: string
  required?: boolean
  type?: 'url'
}

function ProfileTextField({ field, value, disabled, onChange }: {
  field: TextField
  value: string
  disabled: boolean
  onChange: (value: string) => void
}) {
  const id = `profile-${field.name}`
  return (
    <>
      <label htmlFor={id}>{field.label}</label>
      <input id={id} type={field.type ?? 'text'} autoComplete={field.autoComplete}
        maxLength={field.maxLength} required={field.required} disabled={disabled}
        placeholder={field.type === 'url' ? 'https://github.com/username' : undefined}
        value={value} onChange={(event) => onChange(event.target.value)} />
    </>
  )
}
