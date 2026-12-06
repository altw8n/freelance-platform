import { useState, type FormEvent } from 'react'
import './App.css'

export default function App() {
  const [title, setTitle] = useState('')
  const [previewTitle, setPreviewTitle] = useState('')

  function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    setPreviewTitle(title.trim())
  }

  return (
    <main className="draft-page">
      <h1>Новая задача</h1>

      <form className="draft-form" onSubmit={handleSubmit}>
        <label htmlFor="task-title">Название задачи</label>
        <input
          id="task-title"
          value={title}
          onChange={(event) => setTitle(event.target.value)}
        />
        <button type="submit" disabled={title.trim() === ''}>
          Показать название
        </button>
      </form>

      <p className="draft-preview" role="status">
        {previewTitle && <>Название черновика: <strong>{previewTitle}</strong></>}
      </p>
    </main>
  )
}
