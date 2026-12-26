import { useState } from 'react'
import { Link } from 'react-router'
import logo from './assets/opus-logo.png'
import { leftHand, rightHand } from './hands'
import './landing.css'

const actions = [
  { title: 'Разместить задачу', role: 'CUSTOMER' },
  { title: 'Найти проект', role: 'FREELANCER' },
] as const

function Actions() {
  return <div className="opus-actions">{actions.map(({ title, role }) => (
    <Link className="opus-action" key={role} to={`/register?role=${role}`}>
      {title}<span aria-hidden="true">↗</span>
    </Link>
  ))}</div>
}

function Hands() {
  const [paused, setPaused] = useState(false)
  return <div className={`opus-artwork${paused ? ' is-paused' : ''}`}>
    <div className="opus-hands" aria-hidden="true">
      <pre className="opus-hand opus-hand-left">{leftHand}</pre>
      <pre className="opus-hand opus-hand-right">{rightHand}</pre>
      <span className="opus-spark" />
    </div>
    <button className="opus-motion-control" type="button" onClick={() => setPaused(!paused)} aria-pressed={paused}>
      {paused ? 'Продолжить анимацию' : 'Пауза анимации'}
    </button>
  </div>
}

export function LandingPage() {
  return <div className="opus-landing">
    <main>
    <section className="opus-hero" aria-labelledby="opus-title">
      <header className="opus-header">
        <Link className="opus-logo" to="/" aria-label="Opus — на главную"><img src={logo} alt="" /></Link>
        <nav className="opus-nav" aria-label="Основная навигация">
          <a href="#how-it-works">Как это работает</a>
          <Link to="/login">Войти <span aria-hidden="true">↗</span></Link>
        </nav>
      </header>
      <div className="opus-hero-main">
        <div className="opus-hero-copy">
          <h1 id="opus-title">Платформа для<br className="opus-desktop-break" /> цифровых задач</h1>
          <Actions />
        </div>
        <Hands />
      </div>
      <a className="opus-scroll" href="#for-whom">Узнать больше <span aria-hidden="true">↓</span></a>
    </section>

    <section className="opus-section opus-audience" id="for-whom" aria-labelledby="audience-title">
      <div className="opus-section-heading"><span>01 / ДЛЯ КОГО</span><h2 id="audience-title">У каждой идеи<br /> есть две стороны.</h2></div>
      <div className="opus-audience-grid">
        <article><span className="opus-number">01</span><h3>Заказчикам</h3><p>Разместите задачу, получите отклики и выберите исполнителя, который подойдёт вашему проекту.</p><Link to="/register?role=CUSTOMER">Разместить задачу <span aria-hidden="true">↗</span></Link></article>
        <article><span className="opus-number">02</span><h3>Исполнителям</h3><p>Заполните профиль и портфолио, находите интересные задачи и отправляйте свои предложения.</p><Link to="/register?role=FREELANCER">Найти проект <span aria-hidden="true">↗</span></Link></article>
      </div>
    </section>
    <section className="opus-section opus-process" id="how-it-works" aria-labelledby="process-title">
      <div className="opus-section-heading"><span>02 / КАК ЭТО РАБОТАЕТ</span><h2 id="process-title">От задачи<br /> к результату.</h2></div>
      <ol className="opus-steps">
        <li><span>01</span><h3>Задача</h3><p>Заказчик описывает и публикует задачу.</p></li>
        <li><span>02</span><h3>Отклики</h3><p>Исполнители предлагают свои условия.</p></li>
        <li><span>03</span><h3>Согласование условий</h3><p>Стороны обсуждают и фиксируют детали работы.</p></li>
        <li><span>04</span><h3>Результат</h3><p>Исполнитель сдаёт работу, заказчик её принимает.</p></li>
      </ol>
    </section>
    <section className="opus-close" aria-labelledby="close-title">
      <span className="opus-eyebrow">ВАША ОЧЕРЕДЬ</span>
      <h2 id="close-title">Начните с того,<br /> что важно вам.</h2>
      <p>Есть задача или желание её решить? Выберите свою сторону.</p>
      <Actions />
    </section>
    </main>
    <footer className="opus-footer"><Link className="opus-logo" to="/" aria-label="Opus — на главную"><img src={logo} alt="" /></Link><span>Платформа для цифровых задач</span><a href="#opus-title">Наверх ↑</a></footer>
  </div>
}
