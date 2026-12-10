import { useEffect, useState } from 'react'
import { Link, useParams, useSearchParams } from 'react-router'
import { reportLink } from '../reports/reportsApi'
import { ProfileReviewsPanel } from '../reviews/ProfileReviewsPanel'
import { ProjectSummary } from './PortfolioEditor'
import { loadPublicProfile, profileErrorMessage, type PublicProfile } from './profileApi'

export function PublicProfilePage({ viewerId }: { viewerId: number }) {
  const { id } = useParams()
  return id ? <ProfileContent key={id} id={id} own={id === String(viewerId)} /> : null
}

function ProfileContent({ id, own }: { id: string; own: boolean }) {
  const [search] = useSearchParams()
  const [data, setData] = useState<PublicProfile>()
  const [error, setError] = useState('')
  const [attempt, setAttempt] = useState(0)
  const taskId = search.get('task')
  const validTask = taskId && /^[1-9]\d*$/.test(taskId)
  const preview = search.get('preview') === '1'

  useEffect(() => {
    const controller = new AbortController()
    loadPublicProfile(id, controller.signal).then((value) => {
      if (!controller.signal.aborted) setData(value)
    }).catch((failure: unknown) => {
      if (!controller.signal.aborted) setError(profileErrorMessage(failure, 'Не удалось загрузить профиль.'))
    })
    return () => controller.abort()
  }, [id, attempt])

  return (
    <main className="workspace profile-public-page">
      <Link to={preview ? (validTask ? `/profile?task=${taskId}` : '/profile') : validTask ? `/tasks/${taskId}` : '/tasks'}>
        {preview ? 'Мой профиль' : validTask ? 'К задаче' : 'Лента'}
      </Link>
      {error && (
        <div>
          <p className="error-message" role="alert">{error}</p>
          <button type="button" className="secondary" onClick={() => {
            setError('')
            setAttempt((current) => current + 1)
          }}>Повторить</button>
        </div>
      )}
      {!error && !data && <p role="status">Загружаем профиль…</p>}
      {data && (
        <>
          <header className="public-profile-intro">
            <div><p className="eyebrow">ПРОФИЛЬ ИСПОЛНИТЕЛЯ</p><h1>{[data.profile.lastName, data.profile.firstName, data.profile.middleName].filter(Boolean).join(' ')}</h1>
            {data.profile.specialization && <p className="task-budget">{data.profile.specialization}</p>}
            {data.profile.about && <p className="task-description">{data.profile.about}</p>}</div>
            <div className="public-profile-meta">{data.profile.university && <p>{data.profile.university}</p>}
            {data.profile.githubUrl && <p><a href={data.profile.githubUrl} target="_blank" rel="noopener noreferrer">GitHub ↗</a></p>}</div>
          </header>
          <div className="public-profile-content"><div className="public-profile-main">
          {data.profile.skills.length > 0 && (
            <section className="task-details-section">
              <h2>Навыки</h2>
              <ul className="profile-skills">
                {data.profile.skills.map((skill) => <li className="profile-skill" key={skill}>{skill}</li>)}
              </ul>
            </section>
          )}
          <section className="task-details-section">
            <h2>Портфолио</h2>
            {data.projects.length === 0 ? <p className="empty-state">Проектов пока нет.</p> : (
              <ul className="task-list">
                {data.projects.map((project) => (
                  <li className="task-item" key={project.id}><ProjectSummary project={project} /></li>
                ))}
              </ul>
            )}
          </section>
          </div><aside className="public-profile-rail"><ProfileReviewsPanel id={id} />
          {!own && <p><Link to={reportLink('USER', id)}>Пожаловаться на профиль</Link></p>}</aside></div>
        </>
      )}
    </main>
  )
}
