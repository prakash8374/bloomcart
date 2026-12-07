import { useEffect, useState } from 'react'

const APP_NAME = 'BloomCart'
const inr = (n) => '₹' + Number(n).toLocaleString('en-IN')

// Shop sections: each maps to product-service filters
const SECTIONS = [
  { key: 'all', label: 'All', icon: '🌸', filter: {} },
  { key: 'electronics', label: 'Electronics', icon: '🔌', filter: { category: 'Electronics' } },
  { key: 'clothes', label: 'Clothes', icon: '👕', filter: { category: 'Clothes' } },
  { key: 'slippers', label: 'Slippers', icon: '🩴', filter: { category: 'Slippers' } },
  { key: 'men', label: 'Men', icon: '👨', filter: { gender: 'Men' } },
  { key: 'women', label: 'Women', icon: '👩', filter: { gender: 'Women' } },
]

async function api(path, { token, method = 'GET', body } = {}) {
  const res = await fetch(path, {
    method,
    headers: {
      'Content-Type': 'application/json',
      ...(token ? { Authorization: 'Bearer ' + token } : {}),
    },
    body: body ? JSON.stringify(body) : undefined,
  })
  const data = await res.json().catch(() => ({}))
  if (!res.ok) throw Object.assign(new Error(data.error || 'Request failed'), { status: res.status })
  return data
}

function Brand() {
  return <span className="brand">🌸 {APP_NAME}</span>
}

function Login({ onAuth, goSignup }) {
  const [username, setUsername] = useState('')
  const [password, setPassword] = useState('')
  const [error, setError] = useState('')

  const submit = async (e) => {
    e.preventDefault()
    setError('')
    try {
      const data = await api('/api/auth/login', { method: 'POST', body: { username, password } })
      onAuth(data.token, data.username)
    } catch (err) {
      setError(err.message)
    }
  }

  return (
    <div className="auth-wrap">
      <form className="card auth" onSubmit={submit}>
        <h1><Brand /></h1>
        <p className="muted">Welcome back! Sign in to continue shopping.</p>
        <label>Username<input value={username} onChange={(e) => setUsername(e.target.value)} autoFocus required /></label>
        <label>Password<input type="password" value={password} onChange={(e) => setPassword(e.target.value)} required /></label>
        {error && <p className="error">{error}</p>}
        <button className="primary">Sign in</button>
        <p className="switch">New to {APP_NAME}? <button type="button" className="link" onClick={goSignup}>Create an account</button></p>
        <p className="credit">✨ Ideas by Prakash</p>
      </form>
    </div>
  )
}

function Signup({ onAuth, goLogin }) {
  const [form, setForm] = useState({ fullName: '', username: '', email: '', phone: '', address: '', password: '', confirm: '' })
  const [error, setError] = useState('')
  const set = (k) => (e) => setForm({ ...form, [k]: e.target.value })

  const submit = async (e) => {
    e.preventDefault()
    setError('')
    if (form.password !== form.confirm) return setError('Passwords do not match')
    try {
      const { confirm, ...body } = form
      const data = await api('/api/auth/signup', { method: 'POST', body })
      onAuth(data.token, data.username)
    } catch (err) {
      setError(err.message)
    }
  }

  return (
    <div className="auth-wrap">
      <form className="card auth wide" onSubmit={submit}>
        <h1><Brand /></h1>
        <p className="muted">Create your account. It takes less than a minute.</p>
        <div className="two-col">
          <label>Full name *<input value={form.fullName} onChange={set('fullName')} required autoFocus /></label>
          <label>Username *<input value={form.username} onChange={set('username')} required placeholder="3-20 chars" /></label>
          <label>Email *<input type="email" value={form.email} onChange={set('email')} required /></label>
          <label>Phone<input value={form.phone} onChange={set('phone')} placeholder="Optional" /></label>
        </div>
        <label>Delivery address<textarea rows="2" value={form.address} onChange={set('address')} placeholder="Optional" /></label>
        <div className="two-col">
          <label>Password *<input type="password" value={form.password} onChange={set('password')} required placeholder="Min 6 chars" /></label>
          <label>Confirm password *<input type="password" value={form.confirm} onChange={set('confirm')} required /></label>
        </div>
        {error && <p className="error">{error}</p>}
        <button className="primary">Create account</button>
        <p className="switch">Already have an account? <button type="button" className="link" onClick={goLogin}>Sign in</button></p>
        <p className="credit">✨ Ideas by Prakash</p>
      </form>
    </div>
  )
}

function Products({ token, onCartChange, notify }) {
  const [section, setSection] = useState('all')
  const [query, setQuery] = useState('')
  const [products, setProducts] = useState([])

  useEffect(() => {
    const params = new URLSearchParams(SECTIONS.find((s) => s.key === section).filter)
    if (query.trim()) params.set('q', query.trim())
    const t = setTimeout(() => api('/api/products?' + params).then(setProducts), 200)
    return () => clearTimeout(t)
  }, [section, query])

  const add = async (p) => {
    const cart = await api('/api/cart', { token, method: 'POST', body: { productId: p.id, quantity: 1 } })
    onCartChange(cart)
    notify(`${p.name} added to cart`)
  }

  return (
    <>
      <div className="sections">
        {SECTIONS.map((s) => (
          <button key={s.key} className={section === s.key ? 'chip active' : 'chip'} onClick={() => setSection(s.key)}>
            {s.icon} {s.label}
          </button>
        ))}
        <input className="search" placeholder="Search products…" value={query} onChange={(e) => setQuery(e.target.value)} />
      </div>
      {!products.length && <div className="card empty">No products found.</div>}
      <div className="grid">
        {products.map((p) => (
          <div className="card product" key={p.id}>
            <div className="emoji">{p.image}</div>
            <div className="tags">
              <span className="tag">{p.category}</span>
              {p.gender !== 'Unisex' && <span className={'tag ' + p.gender.toLowerCase()}>{p.gender}</span>}
            </div>
            <h3>{p.name}</h3>
            <p className="muted">{p.description}</p>
            <div className="row">
              <b>{inr(p.price)}</b>
              <button className="primary" onClick={() => add(p)}>Add to cart</button>
            </div>
          </div>
        ))}
      </div>
    </>
  )
}

function Cart({ token, cart, onCartChange, notify, goAccount, goShop }) {
  const remove = async (id) => onCartChange(await api('/api/cart/' + id, { token, method: 'DELETE' }))
  const checkout = async () => {
    const order = await api('/api/cart/checkout', { token, method: 'POST' })
    onCartChange({ items: [], total: 0 })
    notify(`Order ${order.id} placed!`)
    goAccount()
  }

  if (!cart.items.length) {
    return <div className="card empty">Your cart is empty. <button className="link" onClick={goShop}>Start shopping</button></div>
  }
  return (
    <div className="card">
      <table>
        <thead><tr><th>Item</th><th>Price</th><th>Qty</th><th>Subtotal</th><th></th></tr></thead>
        <tbody>
          {cart.items.map(({ product, quantity }) => (
            <tr key={product.id}>
              <td>{product.image} {product.name}</td>
              <td>{inr(product.price)}</td>
              <td>{quantity}</td>
              <td>{inr(product.price * quantity)}</td>
              <td><button className="link" onClick={() => remove(product.id)}>Remove</button></td>
            </tr>
          ))}
        </tbody>
      </table>
      <div className="row total">
        <span>Total: <b>{inr(cart.total)}</b></span>
        <button className="primary" onClick={checkout}>Checkout</button>
      </div>
    </div>
  )
}

function Account({ token }) {
  const [profile, setProfile] = useState(null)
  const [orders, setOrders] = useState([])
  useEffect(() => {
    api('/api/account', { token }).then(setProfile)
    api('/api/orders', { token }).then(setOrders)
  }, [token])

  if (!profile) return null
  const initials = profile.fullName.split(' ').map((w) => w[0]).join('').slice(0, 2).toUpperCase()
  return (
    <>
      <div className="card profile">
        <div className="avatar">{initials}</div>
        <div>
          <h2>{profile.fullName}</h2>
          <p className="muted">@{profile.username}{profile.memberSince && ` · Member since ${new Date(profile.memberSince).toLocaleDateString()}`}</p>
          <p><b>Email:</b> {profile.email}</p>
          <p><b>Phone:</b> {profile.phone || <span className="muted">Not provided</span>}</p>
          <p><b>Address:</b> {profile.address || <span className="muted">Not provided</span>}</p>
        </div>
      </div>
      <div className="card">
        <h2>Order History</h2>
        {!orders.length && <p className="muted">No orders yet.</p>}
        {orders.map((o) => (
          <div key={o.id} className="order">
            <div className="row"><b>{o.id}</b><span className="muted">{new Date(o.placedAt).toLocaleString()}</span></div>
            <div className="muted">{o.items.map((i) => `${i.product.name} × ${i.quantity}`).join(', ')}</div>
            <div>Total: <b>{inr(o.total)}</b></div>
          </div>
        ))}
      </div>
    </>
  )
}

export default function App() {
  const [token, setToken] = useState(localStorage.getItem('token'))
  const [username, setUsername] = useState(localStorage.getItem('username'))
  const [authPage, setAuthPage] = useState('login')
  const [tab, setTab] = useState('products')
  const [cart, setCart] = useState({ items: [], total: 0 })
  const [toast, setToast] = useState('')

  const notify = (msg) => { setToast(msg); setTimeout(() => setToast(''), 2000) }

  const onAuth = (t, u) => {
    localStorage.setItem('token', t)
    localStorage.setItem('username', u)
    setToken(t); setUsername(u); setTab('products')
  }

  const logout = async () => {
    await api('/api/auth/logout', { token, method: 'POST' }).catch(() => {})
    localStorage.clear()
    setToken(null); setAuthPage('login')
  }

  useEffect(() => {
    if (!token) return
    // also detects a stale token
    api('/api/cart', { token }).then(setCart).catch((e) => e.status === 401 && logout())
  }, [token])

  if (!token) {
    return authPage === 'login'
      ? <Login onAuth={onAuth} goSignup={() => setAuthPage('signup')} />
      : <Signup onAuth={onAuth} goLogin={() => setAuthPage('login')} />
  }

  const count = cart.items.reduce((n, i) => n + i.quantity, 0)
  return (
    <>
      <header>
        <Brand />
        <nav>
          <button className={tab === 'products' ? 'active' : ''} onClick={() => setTab('products')}>Shop</button>
          <button className={tab === 'cart' ? 'active' : ''} onClick={() => setTab('cart')}>Cart ({count})</button>
          <button className={tab === 'account' ? 'active' : ''} onClick={() => setTab('account')}>Account</button>
        </nav>
        <span>Hi, {username} <button className="link light" onClick={logout}>Logout</button></span>
      </header>
      <main>
        {tab === 'products' && <Products token={token} onCartChange={setCart} notify={notify} />}
        {tab === 'cart' && <Cart token={token} cart={cart} onCartChange={setCart} notify={notify}
                                 goAccount={() => setTab('account')} goShop={() => setTab('products')} />}
        {tab === 'account' && <Account token={token} />}
      </main>
      {toast && <div className="toast">{toast}</div>}
    </>
  )
}
