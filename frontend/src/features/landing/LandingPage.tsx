import { Link } from 'react-router'

function RoleFlow({ items }: { items: string[] }) {
  return (
    <ol className="role-flow" aria-label="Основные действия">
      {items.map((item) => <li key={item}>{item}</li>)}
    </ol>
  )
}

export function LandingPage() {
  return (
    <div className="landing-page">
      <header className="public-header">
        <div className="public-header-inner">
          <Link className="brand-mark-link" to="/" aria-label="На главную">
            <span className="brand-mark" aria-hidden="true" />
          </Link>
          <nav className="public-navigation" aria-label="На этой странице">
            <a href="#how-it-works">Как это работает</a>
            <a href="#for-whom">Участникам</a>
          </nav>
          <div className="public-account-links">
            <Link className="public-login" to="/login">Войти</Link>
            <Link className="button button-primary" to="/register">Создать аккаунт</Link>
          </div>
        </div>
      </header>

      <main>
        <section className="landing-hero" aria-labelledby="landing-title">
          <div className="landing-intro">
            <h1 id="landing-title">Заказчики и исполнители цифровых задач</h1>
            <p>Заказчик описывает работу и выбирает предложение. Исполнитель показывает свои проекты и откликается на задачи.</p>
          </div>

          <div className="role-split">
            <section className="role-panel role-panel-customer" aria-labelledby="customer-title">
              <h2 id="customer-title">Заказчику — найти исполнителя</h2>
              <p className="role-description">Опишите задачу, получите отклики, сравните кандидатов и выберите специалиста.</p>
              <RoleFlow items={['Задача', 'Отклики', 'Выбор']} />
              <Link className="button button-primary role-action" to="/register?role=CUSTOMER">Разместить задачу</Link>
              <p className="role-login">Уже есть аккаунт? <Link to="/login">Войти</Link></p>
            </section>

            <section className="role-panel role-panel-freelancer" aria-labelledby="freelancer-title">
              <h2 id="freelancer-title">Исполнителю — найти проект</h2>
              <p className="role-description">Заполните профиль и портфолио, изучайте задачи и отправляйте свои предложения.</p>
              <RoleFlow items={['Профиль', 'Лента задач', 'Отклик']} />
              <Link className="button button-primary role-action" to="/register?role=FREELANCER">Создать профиль</Link>
              <p className="role-login">Уже есть аккаунт? <Link to="/login">Войти</Link></p>
            </section>
          </div>
        </section>

        <section className="landing-process" id="how-it-works" aria-labelledby="process-title">
          <div className="section-heading">
            <h2 id="process-title">Как проходит работа</h2>
          </div>
          <ol className="process-list">
            <li><span className="process-node" aria-hidden="true" /><div><h3>Опишите задачу</h3><p>Заказчик публикует задачу с описанием и бюджетом.</p></div></li>
            <li><span className="process-node" aria-hidden="true" /><div><h3>Сравните предложения</h3><p>Исполнители отправляют отклики с ценой, сроком и описанием своего подхода.</p></div></li>
            <li><span className="process-node" aria-hidden="true" /><div><h3>Согласуйте условия</h3><p>Выбранный исполнитель и заказчик фиксируют объём работы и условия.</p></div></li>
            <li><span className="process-node" aria-hidden="true" /><div><h3>Передайте результат</h3><p>Исполнитель сдаёт работу, заказчик принимает её или запрашивает исправления.</p></div></li>
          </ol>
        </section>

        <section className="landing-audience" id="for-whom" aria-labelledby="audience-title">
          <div className="section-heading">
            <h2 id="audience-title">Каждый начинает со своей задачи</h2>
          </div>
          <div className="audience-columns">
            <div className="audience-column">
              <h3>Если вам нужен цифровой продукт</h3>
              <p>Создайте задачу, посмотрите предложения и профили исполнителей, затем согласуйте условия и результат.</p>
              <Link to="/register?role=CUSTOMER">Регистрация заказчика</Link>
            </div>
            <div className="audience-column">
              <h3>Если вы готовы выполнять задачи</h3>
              <p>Добавьте навыки и проекты в профиль. Учебные и личные работы тоже помогут показать ваш подход.</p>
              <Link to="/register?role=FREELANCER">Регистрация исполнителя</Link>
            </div>
          </div>
        </section>

        <section className="landing-close" aria-labelledby="start-title">
          <h2 id="start-title">С чего начать</h2>
          <p>Выберите роль при регистрации. После входа откроются разделы, связанные с вашим аккаунтом.</p>
          <div className="form-actions">
            <Link className="button button-primary" to="/register">Создать аккаунт</Link>
            <Link className="button button-secondary" to="/login">Войти</Link>
          </div>
        </section>
      </main>
      <footer className="public-footer">
        <span className="brand-mark" aria-hidden="true" />
        <span>Цифровые задачи и предложения исполнителей</span>
      </footer>
    </div>
  )
}
