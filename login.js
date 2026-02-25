// ═══════════════════════════════════════
//  LOGIN.JS — Autenticação via API JWT
// ═══════════════════════════════════════

const API_CONFIG = Object.freeze({
    BASE_URL: 'http://localhost:8080/api',
    LOGIN_ENDPOINT: '/auth/login'
});

const LOGIN_CONFIG = Object.freeze({
    REDIRECT_URL: 'dashboard.html',
    REDIRECT_DELAY: 1200
});

function togglePw(btn) {
  const inp    = document.getElementById('senha');
  const isText = inp.type === 'text';
  inp.type = isText ? 'password' : 'text';

  if (isText) {
    btn.classList.remove('toggle-active');
  } else {
    btn.classList.add('toggle-active');
  }
}

async function doLogin() {
  const u   = document.getElementById('usuario').value.trim();
  const s   = document.getElementById('senha').value;
  const btn = document.getElementById('btnLogin');

  const contUsuario = document.getElementById('containerUsuario');
  const contSenha   = document.getElementById('containerSenha');
  const errU = document.getElementById('uError');
  const errS = document.getElementById('sError');

  // Limpar erros
  contUsuario.classList.remove('error');
  contSenha.classList.remove('error');
  errU.classList.remove('show');
  errS.classList.remove('show');
  errU.innerText = '';
  errS.innerText = '';

  // Validar campos vazios
  if (!u || !s) {
    if (!u) { contUsuario.classList.add('error'); errU.innerText = 'Por favor, insira o utilizador.'; errU.classList.add('show'); }
    if (!s) { contSenha.classList.add('error');   errS.innerText = 'Por favor, insira a senha.';     errS.classList.add('show'); }
    return;
  }

  // Loading
  btn.classList.add('loading');

  try {
    const response = await fetch(
    `${API_CONFIG.BASE_URL}${API_CONFIG.LOGIN_ENDPOINT}`,
    {
        method: 'POST',
        headers: {
            'Content-Type': 'application/json'
        },
        body: JSON.stringify({
            usuario: u,
            senha: s
        })
    }
);

    const data = await response.json();

    if (response.ok) {
      // Guardar token no sessionStorage
      sessionStorage.setItem('token', data.token);
      sessionStorage.setItem('usuario', data.usuario);

      // Mostrar ecrã de sucesso
      document.getElementById('successMessage').classList.add('active');
        setTimeout(() => {
      window.location.href = LOGIN_CONFIG.REDIRECT_URL;
  }, LOGIN_CONFIG.REDIRECT_DELAY);

    } else {
      btn.classList.remove('loading');
      contSenha.classList.add('error');
      contUsuario.classList.add('error');
      errS.innerText = data.mensagem || 'Utilizador ou senha incorrectos.';
      errS.classList.add('show');
      contSenha.classList.add('shake');
      contSenha.addEventListener('animationend', () => contSenha.classList.remove('shake'), { once: true });
      document.getElementById('senha').value = '';
      document.getElementById('senha').focus();
    }

  } catch (e) {
    btn.classList.remove('loading');
    errS.innerText = 'Erro ao conectar ao servidor.';
    errS.classList.add('show');
  }

  const DOM = {
    usuario: document.getElementById('usuario'),
    senha: document.getElementById('senha'),
    btnLogin: document.getElementById('btnLogin'),

    containerUsuario: document.getElementById('containerUsuario'),
    containerSenha: document.getElementById('containerSenha'),

    usuarioError: document.getElementById('uError'),
    senhaError: document.getElementById('sError'),

    successMessage: document.getElementById('successMessage')
};

function validateDOM() {
    const requiredElements = [
        'usuario',
        'senha',
        'btnLogin',
        'containerUsuario',
        'containerSenha',
        'usuarioError',
        'senhaError',
        'successMessage'
    ];

    const missingElements = requiredElements.filter(
        element => DOM[element] === null
    );

    if (missingElements.length > 0) {
        console.error(
            'Elementos HTML não encontrados:',
            missingElements
        );

        return false;
    }

    return true;
}
}