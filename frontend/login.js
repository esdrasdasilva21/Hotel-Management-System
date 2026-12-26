
// =======================================
// LOGIN.JS — Autenticação e activação
// =======================================

// 1. CONFIGURAÇÕES

const API_CONFIG = Object.freeze({
    BASE_URL: 'http://localhost:8080/api',
    LOGIN_ENDPOINT: '/auth/login',
    ACTIVATION_ENDPOINT: '/auth/ativar'
});



// 2. REFERÊNCIAS DOM

const DOM = {
    loginForm: document.getElementById('loginForm'),
    activationForm: document.getElementById('activationForm'),

    passwordToggle: document.getElementById('passwordToggle'),

    usuario: document.getElementById('usuario'),
    senha: document.getElementById('senha'),
    btnLogin: document.getElementById('btnLogin'),

    activationCode: document.getElementById('activationCode'),
    activationUser: document.getElementById('activationUser'),
    activationPassword: document.getElementById('activationPassword'),
    activationPasswordConfirm: document.getElementById('activationPasswordConfirm'),
    btnActivation: document.getElementById('btnActivation'),

    activationCodeError: document.getElementById('activationCodeError'),
    activationUserError: document.getElementById('activationUserError'),
    activationPasswordError: document.getElementById('activationPasswordError'),
    activationPasswordConfirmError: document.getElementById('activationPasswordConfirmError'),
    activationGeneralError: document.getElementById('activationGeneralError'),

    showActivation: document.getElementById('showActivation'),
    showLogin: document.getElementById('showLogin'),
    loginAccessText: document.getElementById('loginAccessText'),

    pageTitle: document.getElementById('pageTitle'),
    pageSubtitle: document.getElementById('pageSubtitle'),

    containerUsuario: document.getElementById('containerUsuario'),
    containerSenha: document.getElementById('containerSenha'),

    usuarioError: document.getElementById('uError'),
    senhaError: document.getElementById('sError'),

    successMessage: document.getElementById('successMessage'),
    activationSuccess: document.getElementById('activationSuccess'),
    activationSuccessText: document.getElementById('activationSuccessText'),
    backToLoginSuccess: document.getElementById('backToLoginSuccess')
};

// 3. VALIDAÇÃO DO DOM

function validateDOM() {
    const requiredElements = Object.keys(DOM);

    const missingElements = requiredElements.filter(
        element => DOM[element] === null
    );

    if (missingElements.length > 0) {
        console.error('Elementos HTML não encontrados:', missingElements);
        return false;
    }

    return true;
}

// 4. GESTÃO DA SESSÃO

const AuthSession = {
    save(token, usuario, perfil) {
        if (
            !token ||
            !usuario ||
            !['ADMIN', 'FUNCIONARIO'].includes(perfil)
        ) {
            throw new Error('Dados de autenticação inválidos.');
        }

        sessionStorage.setItem('token', token);
        sessionStorage.setItem('usuario', usuario);
        sessionStorage.setItem('perfil', perfil);
    },

    getToken() {
        return sessionStorage.getItem('token');
    },

    getUser() {
        return sessionStorage.getItem('usuario');
    },

    getProfile() {
        return sessionStorage.getItem('perfil');
    },

    isAuthenticated() {
        return Boolean(this.getToken());
    },

    clear() {
        sessionStorage.removeItem('token');
        sessionStorage.removeItem('usuario');
        sessionStorage.removeItem('perfil');
    }
};

// 5. RESPOSTAS DA API

async function parseApiResponse(response) {
    const contentType = response.headers.get('content-type');

    if (!contentType || !contentType.includes('application/json')) {
        const error = new Error(
            'O servidor devolveu uma resposta num formato inesperado.'
        );

        error.name = 'ApiResponseError';
        throw error;
    }

    return await response.json();
}

function getApiErrorMessage(error) {
    if (error.name === 'ApiResponseError') {
        return error.message;
    }

    if (error instanceof TypeError) {
        return 'Não foi possível conectar ao servidor. Verifica a tua conexão.';
    }

    if (error instanceof SyntaxError) {
        return 'O servidor devolveu uma resposta inválida.';
    }

    return 'Ocorreu um erro inesperado. Tenta novamente.';
}

// 6. GESTÃO DOS ERROS DO LOGIN

function clearLoginErrors() {
    DOM.containerUsuario.classList.remove('error');
    DOM.containerSenha.classList.remove('error');

    DOM.usuarioError.classList.remove('show');
    DOM.senhaError.classList.remove('show');

    DOM.usuarioError.textContent = '';
    DOM.senhaError.textContent = '';
}

function validateLoginFields(usuario, senha) {
    let isValid = true;

    if (!usuario.trim()) {
        DOM.containerUsuario.classList.add('error');
        DOM.usuarioError.textContent =
            'Por favor, insere um utilizador válido.';
        DOM.usuarioError.classList.add('show');
        isValid = false;
    }

    if (!senha) {
        DOM.containerSenha.classList.add('error');
        DOM.senhaError.textContent = 'Por favor, insere a senha.';
        DOM.senhaError.classList.add('show');
        isValid = false;
    }

    return isValid;
}

function showLoginError(message) {
    DOM.containerUsuario.classList.add('error');
    DOM.containerSenha.classList.add('error');

    DOM.senhaError.textContent = message;
    DOM.senhaError.classList.add('show');

    DOM.containerSenha.classList.add('shake');

    DOM.containerSenha.addEventListener('animationend', () => {
        DOM.containerSenha.classList.remove('shake');
    }, { once: true });

    DOM.senha.value = '';
    DOM.senha.focus();
}

// 7. ESTADO DOS BOTÕES

function setButtonLoading(button, isLoading) {
    button.classList.toggle('loading', isLoading);
    button.disabled = isLoading;
    button.setAttribute('aria-busy', String(isLoading));
}

// 8. VISIBILIDADE DA SENHA

function togglePw() {
    const isText = DOM.senha.type === 'text';

    DOM.senha.type = isText ? 'password' : 'text';
    DOM.passwordToggle.classList.toggle('toggle-active', !isText);
    DOM.passwordToggle.setAttribute(
        'aria-label',
        isText ? 'Mostrar senha' : 'Ocultar senha'
    );
}

// 9. LOGIN

async function doLogin() {
    if (DOM.btnLogin.disabled) return;

    const usuario = DOM.usuario.value.trim();
    const senha = DOM.senha.value;

    clearLoginErrors();

    if (!validateLoginFields(usuario, senha)) return;

    setButtonLoading(DOM.btnLogin, true);

    try {
        const response = await fetch(
            `${API_CONFIG.BASE_URL}${API_CONFIG.LOGIN_ENDPOINT}`,
            {
                method: 'POST',
                headers: {
                    'Content-Type': 'application/json'
                },
                body: JSON.stringify({ usuario, senha })
            }
        );

        const data = await parseApiResponse(response);

        if (!response.ok) {
            showLoginError(
                typeof data.message === 'string'
                    ? data.message
                    : 'Utilizador ou palavra-passe incorrectos.'
            );
            return;
        }

        if (
            typeof data.token !== 'string' ||
            !data.token ||
            typeof data.usuario !== 'string' ||
            !data.usuario ||
            !['ADMIN', 'FUNCIONARIO'].includes(data.perfil)
        ) {
            throw new Error('Resposta de autenticação incompleta ou inválida.');
        }

        AuthSession.save(
            data.token,
            data.usuario,
            data.perfil
        );

        const destino = data.perfil === 'ADMIN'
            ? LOGIN_CONFIG.ADMIN_REDIRECT_URL
            : LOGIN_CONFIG.FUNCIONARIO_REDIRECT_URL;

        DOM.successMessage.classList.add('active');

        window.setTimeout(() => {
            window.location.href = destino;
        }, LOGIN_CONFIG.REDIRECT_DELAY);

    } catch (error) {
        console.error('Erro durante o login:', error);

        DOM.senhaError.textContent = getApiErrorMessage(error);
        DOM.senhaError.classList.add('show');

    } finally {
        setButtonLoading(DOM.btnLogin, false);
    }
}

// 10. GESTÃO DA ACTIVACÃO

function clearActivationErrors() {
    const errors = [
        DOM.activationCodeError,
        DOM.activationUserError,
        DOM.activationPasswordError,
        DOM.activationPasswordConfirmError
    ];

    errors.forEach(error => {
        error.textContent = '';
        error.classList.remove('show');
    });

    DOM.activationGeneralError.textContent = '';
    DOM.activationGeneralError.classList.remove('show');
}

function showActivationFieldError(element, message) {
    element.textContent = message;
    element.classList.add('show');
}

function validateActivationFields(codigo, usuario, senha, confirmacao) {
    let valid = true;

    if (!codigo) {
        showActivationFieldError(
            DOM.activationCodeError,
            'O código de activação é obrigatório.'
        );
        valid = false;
    }

    if (!/^[a-zA-Z0-9._-]{3,40}$/.test(usuario)) {
        showActivationFieldError(
            DOM.activationUserError,
            'O utilizador deve ter entre 3 e 40 caracteres e usar apenas letras, números, ponto, hífen ou sublinhado.'
        );
        valid = false;
    }

    if (senha.length < 12 || senha.length > 128) {
        showActivationFieldError(
            DOM.activationPasswordError,
            'A senha deve ter entre 12 e 128 caracteres.'
        );
        valid = false;
    }

    if (senha !== confirmacao) {
        showActivationFieldError(
            DOM.activationPasswordConfirmError,
            'As senhas não coincidem.'
        );
        valid = false;
    }

    return valid;
}

async function doActivation() {
    if (DOM.btnActivation.disabled) return;

    clearActivationErrors();

    const codigo = DOM.activationCode.value.trim();
    const usuario = DOM.activationUser.value.trim();
    const senha = DOM.activationPassword.value;
    const confirmacao = DOM.activationPasswordConfirm.value;

    if (!validateActivationFields(codigo, usuario, senha, confirmacao)) {
        return;
    }

    setButtonLoading(DOM.btnActivation, true);

    try {
        const response = await fetch(
            `${API_CONFIG.BASE_URL}${API_CONFIG.ACTIVATION_ENDPOINT}`,
            {
                method: 'POST',
                headers: {
                    'Content-Type': 'application/json'
                },
                body: JSON.stringify({
                    codigo,
                    usuario,
                    senha
                })
            }
        );

        const data = await parseApiResponse(response);

        if (!response.ok) {
            DOM.activationGeneralError.textContent =
                typeof data.message === 'string'
                    ? data.message
                    : 'Não foi possível activar a conta.';

            DOM.activationGeneralError.classList.add('show');
            return;
        }

        DOM.activationForm.hidden = true;
        DOM.showActivation.hidden = true;
        DOM.showLogin.hidden = true;
        DOM.loginAccessText.hidden = true;

        DOM.pageTitle.textContent = 'Conta activada';
        DOM.pageSubtitle.textContent = 'Gestão Hoteleira Inteligente';

        DOM.activationSuccessText.textContent =
            data.message || 'Conta activada com sucesso. Já pode iniciar sessão.';

        DOM.activationSuccess.classList.add('active');

        DOM.activationForm.reset();

    } catch (error) {
        console.error('Erro durante a activação:', error);

        DOM.activationGeneralError.textContent =
            getApiErrorMessage(error);

        DOM.activationGeneralError.classList.add('show');

    } finally {
        setButtonLoading(DOM.btnActivation, false);
    }
}

// 11. ALTERNAR ENTRE LOGIN E ACTIVAÇÃO

function showActivationForm() {
    clearActivationErrors();

    DOM.loginForm.hidden = true;
    DOM.activationForm.hidden = false;

    DOM.showActivation.hidden = true;
    DOM.showLogin.hidden = false;
    DOM.loginAccessText.hidden = true;

    DOM.pageTitle.textContent = 'Activar conta';
    DOM.pageSubtitle.textContent =
        'Introduz o código fornecido pelo administrador.';

    DOM.activationCode.focus();
}

function showLoginForm() {
    clearActivationErrors();

    DOM.activationForm.hidden = true;
    DOM.loginForm.hidden = false;

    DOM.showActivation.hidden = false;
    DOM.showLogin.hidden = true;
    DOM.loginAccessText.hidden = false;

    DOM.pageTitle.textContent = 'Bem-vindo de volta';
    DOM.pageSubtitle.textContent = 'Gestão Hoteleira Inteligente';
}

function returnToLoginAfterActivation() {
    DOM.activationSuccess.classList.remove('active');

    DOM.activationCode.value = '';
    DOM.activationUser.value = '';
    DOM.activationPassword.value = '';
    DOM.activationPasswordConfirm.value = '';

    DOM.usuario.value = DOM.activationUser.value;

    showLoginForm();
}

// 12. INICIALIZAÇÃO DOS EVENTOS

function initializeLoginEvents() {
    if (!validateDOM()) return;

    DOM.loginForm.addEventListener('submit', event => {
        event.preventDefault();
        doLogin();
    });

    DOM.activationForm.addEventListener('submit', event => {
        event.preventDefault();
        doActivation();
    });

    DOM.passwordToggle.addEventListener('click', togglePw);

    DOM.showActivation.addEventListener('click', showActivationForm);

    DOM.showLogin.addEventListener('click', showLoginForm);

    DOM.backToLoginSuccess.addEventListener(
        'click',
        returnToLoginAfterActivation
    );
}

initializeLoginEvents();