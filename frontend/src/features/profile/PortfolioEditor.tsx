import { useEffect, useState, type FormEvent } from 'react'
import {
  deleteProject, loadProjects, profileErrorMessage, saveProject,
  type PortfolioProject, type ProjectInput, type ProjectType,
} from './profileApi'

const projectTypeLabels: Record<ProjectType, string> = {
  STUDY: 'Учебный проект',
  PERSONAL: 'Личный проект',
  EXTERNAL: 'Внешний проект',
}
const emptyProject: ProjectInput = {
  title: '', type: 'STUDY', description: '', contribution: '', projectUrl: '',
}

export function PortfolioEditor() {
  const [projects, setProjects] = useState<PortfolioProject[]>()
  const [editor, setEditor] = useState<PortfolioProject | 'new'>()
  const [deleting, setDeleting] = useState<number>()
  const [pendingDelete, setPendingDelete] = useState(false)
  const [loadError, setLoadError] = useState('')
  const [deleteError, setDeleteError] = useState('')
  const [notice, setNotice] = useState('')
  const [attempt, setAttempt] = useState(0)

  useEffect(() => {
    const controller = new AbortController()
    loadProjects(controller.signal).then((value) => {
      if (!controller.signal.aborted) setProjects(value)
    }).catch((failure: unknown) => {
      if (!controller.signal.aborted) setLoadError(profileErrorMessage(failure, 'Не удалось загрузить проекты.'))
    })
    return () => controller.abort()
  }, [attempt])

  async function remove(id: number) {
    if (pendingDelete) return
    setPendingDelete(true)
    setDeleteError('')
    try {
      await deleteProject(id)
      setProjects((current) => current?.filter((project) => project.id !== id))
      setDeleting(undefined)
      setNotice('Проект удалён.')
    } catch (failure) {
      setDeleteError(profileErrorMessage(failure, 'Не удалось удалить проект. Попробуйте ещё раз.'))
    } finally {
      setPendingDelete(false)
    }
  }

  if (!projects) {
    return loadError ? (
      <div>
        <p className="error-message" role="alert">{loadError}</p>
        <button type="button" className="secondary" onClick={() => {
          setLoadError('')
          setAttempt((current) => current + 1)
        }}>Повторить</button>
      </div>
    ) : <p role="status">Загружаем проекты…</p>
  }

  return (
    <div className="profile-portfolio">
      {notice && <p className="notice" role="status">{notice}</p>}
      {projects.length === 0 && !editor && <p className="empty-state">Добавьте учебный, личный или внешний проект.</p>}
      {!editor && deleting === undefined && (
        <div className="form-actions">
          <button type="button" className="secondary" onClick={() => {
            setNotice('')
            setEditor('new')
          }}>Добавить проект</button>
        </div>
      )}
      {editor && (
        <ProjectForm key={editor === 'new' ? 'new' : editor.id} project={editor === 'new' ? undefined : editor}
          onCancel={() => setEditor(undefined)} onSave={(saved) => {
            setProjects((current) => current?.some((project) => project.id === saved.id)
              ? current.map((project) => project.id === saved.id ? saved : project)
              : [saved, ...(current ?? [])])
            setEditor(undefined)
            setNotice('Проект сохранён.')
          }} />
      )}
      {projects.length > 0 && (
        <ul className="task-list">
          {projects.map((project) => (
            <li className="task-item" key={project.id}>
              <ProjectSummary project={project} />
              {deleting === project.id ? (
                <>
                  <p className="field-note">Проект будет удалён из портфолио.</p>
                  {deleteError && <p className="error-message" role="alert">{deleteError}</p>}
                  <div className="form-actions">
                    <button type="button" onClick={() => void remove(project.id)} disabled={pendingDelete}>
                      {pendingDelete ? 'Удаляем…' : 'Подтвердить удаление'}
                    </button>
                    <button type="button" className="secondary" disabled={pendingDelete}
                      onClick={() => setDeleting(undefined)}>Отмена</button>
                  </div>
                </>
              ) : !editor && deleting === undefined && (
                <div className="form-actions">
                  <button type="button" className="secondary" onClick={() => {
                    setNotice('')
                    setEditor(project)
                  }}>Редактировать</button>
                  <button type="button" className="secondary" onClick={() => {
                    setNotice('')
                    setDeleteError('')
                    setDeleting(project.id)
                  }}>Удалить</button>
                </div>
              )}
            </li>
          ))}
        </ul>
      )}
    </div>
  )
}

export function ProjectSummary({ project }: { project: PortfolioProject }) {
  return (
    <>
      <h3>{project.title}</h3>
      <p className="field-note">{projectTypeLabels[project.type]}</p>
      <p className="task-description">{project.description}</p>
      <p className="task-description"><strong>Личный вклад. </strong>{project.contribution}</p>
      {project.projectUrl && <a href={project.projectUrl} target="_blank" rel="noopener noreferrer">Открыть проект</a>}
    </>
  )
}

function ProjectForm({ project, onSave, onCancel }: {
  project?: PortfolioProject
  onSave: (project: PortfolioProject) => void
  onCancel: () => void
}) {
  const [fields, setFields] = useState<ProjectInput>(project ? {
    title: project.title, type: project.type, description: project.description,
    contribution: project.contribution, projectUrl: project.projectUrl ?? '',
  } : emptyProject)
  const [pending, setPending] = useState(false)
  const [error, setError] = useState('')
  const [linkError, setLinkError] = useState('')

  function update<K extends keyof ProjectInput>(field: K, value: ProjectInput[K]) {
    setFields((current) => ({ ...current, [field]: value }))
    setError('')
    if (field === 'projectUrl') setLinkError('')
  }

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (pending) return
    const projectUrl = fields.projectUrl.trim()
    if (projectUrl && !isPublicLink(projectUrl)) {
      setLinkError('Укажите публичную ссылку, начинающуюся с https://.')
      return
    }
    if (!fields.title.trim() || !fields.description.trim() || !fields.contribution.trim()) {
      setError('Заполните название, описание и личный вклад.')
      return
    }
    setPending(true)
    setError('')
    try {
      onSave(await saveProject({ ...fields, projectUrl }, project?.id))
    } catch (failure) {
      setError(profileErrorMessage(failure, 'Не удалось сохранить проект. Проверьте поля и попробуйте ещё раз.'))
    } finally {
      setPending(false)
    }
  }

  return (
    <form className="field-layout profile-project-form" aria-label={project ? 'Редактировать проект' : 'Добавить проект'}
      aria-busy={pending} onSubmit={(event) => void submit(event)}>
      <h3>{project ? 'Редактирование проекта' : 'Новый проект'}</h3>
      <label htmlFor="project-title">Название проекта</label>
      <input id="project-title" required maxLength={150} value={fields.title} disabled={pending}
        onChange={(event) => update('title', event.target.value)} />
      <label htmlFor="project-type">Тип проекта</label>
      <select id="project-type" value={fields.type} disabled={pending}
        onChange={(event) => update('type', event.target.value as ProjectType)}>
        {Object.entries(projectTypeLabels).map(([type, label]) => <option key={type} value={type}>{label}</option>)}
      </select>
      <label htmlFor="project-description">Описание проекта</label>
      <textarea id="project-description" required maxLength={2000} rows={4} value={fields.description}
        disabled={pending} onChange={(event) => update('description', event.target.value)} />
      <label htmlFor="project-contribution">Личный вклад</label>
      <textarea id="project-contribution" required maxLength={2000} rows={4} value={fields.contribution}
        disabled={pending} onChange={(event) => update('contribution', event.target.value)} />
      <label htmlFor="project-url">Ссылка (необязательно)</label>
      <input id="project-url" type="url" maxLength={2048} value={fields.projectUrl} disabled={pending}
        aria-invalid={Boolean(linkError)} aria-describedby={linkError ? 'project-link-error' : undefined}
        onChange={(event) => update('projectUrl', event.target.value)} />
      {linkError && <p className="error-message" id="project-link-error" role="alert">{linkError}</p>}
      {error && <p className="error-message" role="alert">{error}</p>}
      <div className="form-actions">
        <button type="submit" disabled={pending}>{pending ? 'Сохраняем…' : 'Сохранить проект'}</button>
        <button type="button" className="secondary" disabled={pending} onClick={onCancel}>Отмена</button>
      </div>
    </form>
  )
}

function isPublicLink(value: string): boolean {
  if (/[\\\s]/.test(value)) return false
  try {
    const url = new URL(value)
    const host = url.hostname.replace(/\.$/, '')
    const localSuffixes = ['localhost', 'local', 'internal', 'lan', 'home', 'test', 'invalid', 'example', 'onion', 'arpa']
    return url.protocol === 'https:' && !url.username && !url.password
      && /^(?:[a-z0-9-]+\.)+[a-z][a-z0-9-]*$/.test(host)
      && !localSuffixes.includes(host.split('.').pop() ?? '')
  } catch {
    return false
  }
}
