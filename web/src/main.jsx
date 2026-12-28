import { useState, useEffect, useRef } from 'react'
import { createRoot } from 'react-dom/client'
import { Planner } from './Planner'
import './style.css'
import { mobile, derive, manage } from './mobile'

const admin = mobile || location.pathname === '/admin'
function Login({ login, busy, message }) {
  const [create, setCreate] = useState(false)
  return (
    <section className="login">
      <div className="hero">
        <b>{admin ? 'ADMINISTRATION' : 'DAILY PLANNER'}</b>
        <h1>
          {admin ? 'Manage your' : 'One day'}
          <br />
          {admin ? 'workspace.' : 'at a time.'}
        </h1>
      </div>
      <form
        onSubmit={(e) => {
          e.preventDefault()
          login(Object.fromEntries(new FormData(e.currentTarget)), create)
        }}
      >
        <h2>
          {admin
            ? 'Admin sign in'
            : create
              ? 'Create your account'
              : 'Welcome back'}
        </h2>
        {admin ? (
          <label>
            {mobile ? 'Admin password' : 'Admin token'}
            <input type="password" autoComplete="off" name="secret" required />
          </label>
        ) : (
          <>
            <div className="tabs">
              {['Sign in', 'Create account'].map((label, i) => (
                <button
                  key={label}
                  type="button"
                  className={create === !!i ? 'active' : ''}
                  onClick={() => setCreate(!!i)}
                >
                  {label}
                </button>
              ))}
            </div>
            {create ? (
              <p>
                Keep your ID for future sign-ins. Administrators can read and
                edit synced tasks and notes.
              </p>
            ) : (
              <label>
                Account ID
                <input name="id" required />
              </label>
            )}
            <label>
              Password
              <input name="password" type="password" minLength={8} required />
            </label>
            <small>8 characters minimum, up to 64 UTF-8 bytes.</small>
          </>
        )}
        {message && (
          <p className="danger" role="status">
            {message}
          </p>
        )}
        <button disabled={busy} className="primary">
          {busy
            ? 'Connecting…'
            : admin
              ? 'Unlock console'
              : create
                ? 'Create account'
                : 'Open planner →'}
        </button>
      </form>
    </section>
  )
}

function Directory({ data, refresh, open, modal, api }) {
  const [query, search] = useState('')
  const users = data.users.filter((u) =>
    (u.name + ' ' + u.id).toLowerCase().includes(query.toLowerCase()),
  )
  function configure() {
    modal(
      'Database and Gemini',
      <>
        <small>
          {mobile &&
            'The web service validates changes when it runs. This app stays connected to its original database. '}
          Leave secrets blank to keep them. Changing databases does not migrate
          accounts.
        </small>
        <label>
          Provisioned Neon owner URL
          <input type="password" name="url" />
        </label>
        <label>
          Gemini model
          <input name="model" defaultValue={data.model} required />
        </label>
        <label>
          New Gemini key
          <input type="password" name="key" />
        </label>
      </>,
      async (values) => {
        await api('configure', values)
        await refresh()
      },
      mobile ? 'Queue validation' : 'Test and apply',
    )
  }
  return (
    <div className="stack">
      <div className="row">
        <h1>Accounts</h1>
        <button onClick={refresh}>Refresh</button>
      </div>
      <small>
        {data.host} · {data.users.length} profiles
      </small>
      {data.status && <p role="status">{data.status}</p>}
      <button onClick={configure}>Database &amp; Gemini</button>
      <input
        type="search"
        placeholder="Find by name or ID"
        aria-label="Find account"
        value={query}
        onChange={(e) => search(e.target.value)}
      />
      {users.map((u) => (
        <article key={u.id}>
          <button onClick={() => open(u.id)}>
            <strong>
              {u.name} · {u.tasks} tasks
            </strong>
            <small>{u.id}</small>
          </button>
        </article>
      ))}
      {!users.length && <p>No matching accounts.</p>}
    </div>
  )
}

function Modal({ dialog, close, run, busy, message }) {
  const ref = useRef(null)
  useEffect(() => {
    ref.current.showModal()
  }, [])
  return (
    <dialog
      ref={ref}
      onCancel={(e) => {
        e.preventDefault()
        if (!busy) close()
      }}
    >
      <form
        onSubmit={(e) => {
          e.preventDefault()
          const values = Object.fromEntries(new FormData(e.currentTarget))
          run(async () => {
            await dialog.save?.(values)
            close()
          })
        }}
      >
        <h2>{dialog.title}</h2>
        {dialog.content}
        {message && <p role="status">{message}</p>}
        <div className="row">
          <button type="button" disabled={busy} onClick={close}>
            {dialog.save ? 'Cancel' : 'Done'}
          </button>
          {dialog.save && (
            <button className="primary" disabled={busy}>
              {busy ? 'Saving…' : dialog.caption}
            </button>
          )}
        </div>
      </form>
    </dialog>
  )
}

function App() {
  const key = useRef('')
  const [account, setAccount] = useState(null),
    [directory, setDirectory] = useState(null)
  const [busy, setBusy] = useState(false),
    [message, notify] = useState(''),
    [dialog, setDialog] = useState(null)
  const [tab, setTab] = useState('Plan')
  const modal = (title, content, save, caption = 'Save changes') => {
    notify('')
    setDialog({ title, content, save, caption })
  }
  const close = () => {
    setDialog(null)
    notify('')
  }
  async function run(fn) {
    if (busy) return
    setBusy(true)
    notify('')
    try {
      await fn()
    } catch (error) {
      notify(error.message)
    } finally {
      setBusy(false)
    }
  }
  async function api(action, data = {}) {
    if (mobile) return manage(key.current, action, data)
    const response = await fetch(admin ? '/manage' : '/api', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ ...data, action, admin: key.current }),
    })
    const result = await response.json()
    if (result.error) throw Error(result.error)
    return result
  }
  async function users() {
    setDirectory(await api('list'))
    setAccount(null)
    setTab('Plan')
  }
  async function read(session) {
    setAccount({ ...session, ...(await api(admin ? 'open' : 'read', session)) })
  }
  useEffect(() => {
    if (!admin && sessionStorage.session)
      run(() => read(JSON.parse(sessionStorage.session)))
  }, [])
  function signOut() {
    key.current = ''
    if (!admin) sessionStorage.removeItem('session')
    startSession()
  }
  useEffect(() => {
    if (!mobile || !directory) return
    let timer
    function reset() {
      clearTimeout(timer)
      timer = setTimeout(signOut, 5 * 60 * 1000)
    }
    reset()
    window.addEventListener('pointerdown', reset)
    window.addEventListener('keydown', reset)
    return () => {
      clearTimeout(timer)
      window.removeEventListener('pointerdown', reset)
      window.removeEventListener('keydown', reset)
    }
  }, [directory])
  function login(values, create) {
    run(async () => {
      if (admin) {
        key.current = mobile ? await derive(values.secret) : values.secret
        try {
          await users()
        } catch (error) {
          key.current = ''
          throw error
        }
        return
      }
      const result = await api(create ? 'create' : 'restore', values)
      const { id, token } = result
      sessionStorage.session = JSON.stringify({ id, token })
      setAccount(result)
      if (create)
        modal(
          'Save your account ID',
          <>
            <p>Copy this ID to sign in again with your password.</p>
            <input readOnly value={id} />
          </>,
        )
    })
  }
  return (
    <>
      <header>
        <span id="brand">
          <svg width="34" height="34" viewBox="0 0 36 36" aria-hidden="true">
            <rect width="36" height="36" rx="11" fill="#19594e" />
            <path
              d="M8 18l7 7 13-15"
              fill="none"
              stroke="#d1eead"
              strokeWidth="4"
              strokeLinecap="round"
              strokeLinejoin="round"
            />
          </svg>
          Sankalp
        </span>
        {account && (
          <nav>
            {admin && <button onClick={() => run(users)}>Accounts</button>}
            {['Plan', 'Notes', 'Quiet', 'Settings'].map((t) => (
              <button
                key={t}
                className={tab === t ? 'active' : ''}
                onClick={() => setTab(t)}
              >
                {t}
              </button>
            ))}
          </nav>
        )}
        {(account || directory) && <button onClick={signOut}>Sign out</button>}
      </header>
      <main aria-busy={busy}>
        {account ? (
          <Planner
            {...{
              account,
              setAccount,
              admin,
              api,
              run,
              tab,
              users,
              modal,
              close,
              notify,
              signOut,
              busy,
            }}
            refresh={() =>
              run(() => read({ id: account.id, token: account.token }))
            }
          />
        ) : directory ? (
          <Directory
            data={directory}
            refresh={() => run(users)}
            open={(id) => run(() => read({ id }))}
            {...{ modal, api }}
          />
        ) : (
          <Login {...{ login, busy, message }} />
        )}
      </main>
      {dialog ? (
        <Modal {...{ dialog, close, run, busy, message }} />
      ) : (
        (account || directory) &&
        message && (
          <output role="status" onClick={() => notify('')}>
            {message}
          </output>
        )
      )}
    </>
  )
}
const root = createRoot(document.getElementById('root'))
let session = 0
function startSession() {
  root.render(<App key={++session} />)
}
startSession()
