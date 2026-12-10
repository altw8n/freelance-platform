import { useEffect, useState, type FormEvent } from 'react'
import { Link, useSearchParams } from 'react-router'
import { PortfolioEditor } from './PortfolioEditor'
import { loadProfile, profileErrorMessage, saveProfile, type ProfileFields } from './profileApi'

type ProfileLoad =
  | { status: 'loading' }
  | { status: 'ready'; fields: ProfileFields }
  | { status: 'error'; message: string }

const textFields: readonly TextField[] = [
  { name: 'firstName', label: 'Имя', maxLength: 100, autoComplete: 'given-name', required: true },
  { name: 'lastName', label: 'Фамилия', maxLength: 100, autoComplete: 'family-name', required: true },
  { name: 'middleName', label: 'Отчество (необязательно)', maxLength: 100, autoComplete: 'additional-name' },
  { name: 'specialization', label: 'Специализация (необязательно)', maxLength: 120 },
  { name: 'university', label: 'Вуз (необязательно)', maxLength: 255 },
  { name: 'githubUrl', label: 'GitHub (необязательно)', maxLength: 255, type: 'url' },
]

export function ProfilePage({ userId }: { userId: number }) {
  const [query] = useSearchParams()
  const taskId = query.get('task')
  const taskPath = taskId && /^[1-9]\d*$/.test(taskId) ? `/tasks/${taskId}` : undefined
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
    <main className="workspace profile-page">
      <header className="page-heading"><div><p className="eyebrow">ПРОФИЛЬ И ПОРТФОЛИО</p><h1>Мой профиль</h1><p>Расскажите о специализации и проектах, которые показывают ваш подход.</p></div></header>
      {taskPath && <Link to={taskPath}>Вернуться к задаче</Link>}
      {profile.status === 'ready' && (
        <ProfileEditor key={userId} initialFields={profile.fields} userId={userId} taskPath={taskPath} />
      )}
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

function ProfileEditor({ initialFields, userId, taskPath }: {
  initialFields: ProfileFields
  userId: number
  taskPath?: string
}) {
  const [profileExists, setProfileExists] = useState(Boolean(initialFields.firstName && initialFields.lastName))
  const previewQuery = taskPath ? `?preview=1&task=${taskPath.split('/').pop()}` : '?preview=1'

  return (
    <div className="profile-editor-layout">
      <section className="profile-editor-main">
      <div className="profile-section-heading"><span className="eyebrow">ОСНОВНАЯ ИНФОРМАЦИЯ</span>{profileExists && <Link to={`/freelancers/${userId}${previewQuery}`}>Предпросмотр профиля ↗</Link>}</div>
      <ProfileForm initialFields={initialFields} onSave={() => setProfileExists(true)} />
      </section>
      <section className="task-details-section profile-portfolio-rail">
        <h2>Портфолио</h2>
        {profileExists ? <PortfolioEditor /> : <p className="field-note">Сохраните имя и фамилию, чтобы добавить проект.</p>}
      </section>
    </div>
  )
}

function ProfileForm({ initialFields, onSave }: { initialFields: ProfileFields; onSave: () => void }) {
  const [fields, setFields] = useState(initialFields)
  const [pending, setPending] = useState(false)
  const [saved, setSaved] = useState(false)
  const [errorMessage, setErrorMessage] = useState('')
  const [skillDraft, setSkillDraft] = useState('')
  const [skillError, setSkillError] = useState('')

  function updateField(name: Exclude<keyof ProfileFields, 'skills'>, value: string) {
    setFields((current) => ({ ...current, [name]: value }))
    setSaved(false)
    setErrorMessage('')
  }

  function skillsWithDraft(): string[] | null {
    const skill = skillDraft.trim().replace(/\s+/g, ' ')
    if (!skill || fields.skills.some((item) => item.toLowerCase() === skill.toLowerCase())) return fields.skills
    if (skill.length > 50 || fields.skills.length >= 20) {
      setSkillError('Можно добавить до 20 навыков, до 50 символов каждый.')
      return null
    }
    return [...fields.skills, skill]
  }

  function addSkill() {
    const skills = skillsWithDraft()
    if (!skills) return
    setFields((current) => ({ ...current, skills }))
    setSkillDraft('')
    setSkillError('')
    setSaved(false)
  }

  async function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (pending) return
    if (!fields.firstName.trim() || !fields.lastName.trim()) {
      setErrorMessage('Укажите имя и фамилию.')
      return
    }
    const skills = skillsWithDraft()
    if (!skills) return

    setPending(true)
    setSaved(false)
    setErrorMessage('')
    try {
      setFields(await saveProfile({ ...fields, skills }))
      setSkillDraft('')
      setSkillError('')
      setSaved(true)
      onSave()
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
      <label htmlFor="profile-skill">Навыки</label>
      <p className="field-note" id="profile-skill-hint">Для отклика нужен хотя бы один навык. Можно добавить до 20.</p>
      <input id="profile-skill" value={skillDraft} disabled={pending} maxLength={50}
        aria-describedby={skillError ? 'profile-skill-hint profile-skill-error' : 'profile-skill-hint'}
        onChange={(event) => {
          setSkillDraft(event.target.value)
          setSkillError('')
        }}
        onKeyDown={(event) => {
          if (event.key === 'Enter' && !event.nativeEvent.isComposing) {
            event.preventDefault()
            addSkill()
          }
        }} />
      {skillError && <p className="error-message" id="profile-skill-error" role="alert">{skillError}</p>}
      <div className="form-actions">
        <button type="button" className="secondary" disabled={pending || !skillDraft.trim()} onClick={addSkill}>Добавить навык</button>
      </div>
      {fields.skills.length > 0 && (
        <ul className="profile-skills" aria-label="Добавленные навыки">
          {fields.skills.map((skill) => (
            <li key={skill}>
              <button type="button" className="secondary" aria-label={`Убрать навык ${skill}`} disabled={pending} onClick={() => {
                setFields((current) => ({ ...current, skills: current.skills.filter((item) => item !== skill) }))
                setSaved(false)
                setSkillError('')
              }}>{skill} <span aria-hidden="true">×</span></button>
            </li>
          ))}
        </ul>
      )}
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
  name: Exclude<keyof ProfileFields, 'skills'>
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
