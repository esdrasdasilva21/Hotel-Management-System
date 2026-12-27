
// ═══════════════════════════════════════════════════════════════
// DASHBOARD.JS — HOTEL MANAGEMENT SYSTEM
// Versão consolidada — Autenticação JWT, API, CRUD e relatórios
// ═══════════════════════════════════════════════════════════════

// ══════════════════════════════════
// CONFIGURAÇÃO
// ══════════════════════════════════

const API = 'http://localhost:8080/api';

let funcionarios = [];
let presencas = [];
let contas = [];
let editingId = null;
let toastTimer = null;
let contaPendenteEmissao = null;

// ══════════════════════════════════
// SEGURANÇA — ESCAPAR HTML.....................
// ══════════════════════════════════  
function escapeHTML(value) {
    return String(value ?? '').replace(/[&<>"']/g, char => ({
        '&': '&amp;',
        '<': '&lt;',
        '>': '&gt;',
        '"': '&quot;',
        "'": '&#39;'
    })[char]);
}

// ══════════════════════════════════
// JWT — AUTENTICAÇÃO
// ══════════════════════════════════
function clearAuthSession() {
    sessionStorage.removeItem('token');
    sessionStorage.removeItem('usuario');
    sessionStorage.removeItem('perfil');
}

function verificarAuth() {
    const token = sessionStorage.getItem('token');
    const perfil = sessionStorage.getItem('perfil');

    if (!token || perfil !== 'ADMIN') {
        clearAuthSession();
        window.location.replace('index.html');
        return false;
    }

    return true;
}

function headers() {
    const token = sessionStorage.getItem('token');

    if (!token) {
        throw new Error('Sessão não encontrada.');
    }

    return {
        'Content-Type': 'application/json',
        'Authorization': `Bearer ${token}`
    };
}

function handleUnauthorized(response) {
    if (response.status === 401) {
        clearAuthSession();
        window.location.replace('index.html');
        return true;
    }

    if (response.status === 403) {
        return true;
    }

    return false;
}

// ══════════════════════════════════
// TRATAMENTO DE ERROS DA API
// ══════════════════════════════════

async function getApiErrorMessage(response) {
    try {
        const text = await response.text();

        if (!text) {
            return `Erro HTTP ${response.status}.`;
        }

        try {
            const data = JSON.parse(text);

            return data.message
                || data.error
                || `Erro HTTP ${response.status}.`;

        } catch {
            return text;
        }

    } catch {
        return `Erro HTTP ${response.status}.`;
    }
}

// ══════════════════════════════════
// API FETCH — REQUISIÇÕES AUTENTICADAS
// ══════════════════════════════════

async function apiFetch(endpoint, options = {}) {
    if (!verificarAuth()) {
        throw new Error('Sessão não encontrada.');
    }

    const response = await fetch(`${API}${endpoint}`, {
        ...options,
        headers: {
            ...headers(),
            ...(options.headers || {})
        }
    });

    if (handleUnauthorized(response)) {
        throw new Error(
            response.status === 401
                ? 'Sessão expirada. Inicia sessão novamente.'
                : 'Não tens permissão para realizar esta operação.'
        );
    }

    if (!response.ok) {
        throw new Error(await getApiErrorMessage(response));
    }

    return response;
}

// ══════════════════════════════════
// CARREGAR DADOS DA API
// ══════════════════════════════════

async function carregarFuncionarios() {
    try {
        const response = await apiFetch('/funcionarios');

        const data = await response.json();

        if (!Array.isArray(data)) {
            throw new Error('Formato de funcionários inválido.');
        }

        funcionarios = data;

        return funcionarios;

    } catch (error) {
        console.error('Erro ao carregar funcionários:', error);

        toast(
            error.message || 'Erro ao carregar funcionários.',
            'danger'
        );

        throw error;
    }
}

async function carregarPresencas() {
    try {
        const response = await apiFetch('/presencas');

        const data = await response.json();

        if (!Array.isArray(data)) {
            throw new Error('Formato de presenças inválido.');
        }

        presencas = data;

        return presencas;

    } catch (error) {
        console.error('Erro ao carregar presenças:', error);

        toast(
            error.message || 'Erro ao carregar presenças.',
            'danger'
        );

        throw error;
    }
}

async function carregarContas() {
    const tbody = document.getElementById('contas-tbody');

    if (tbody) {
        tbody.innerHTML = `
            <tr>
                <td colspan="5" style="text-align:center;padding:24px">
                    A carregar contas...
                </td>
            </tr>
        `;
    }

    try {
        const response = await apiFetch('/auth/contas');
        const data = await response.json();

        if (!data || !Array.isArray(data.contas)) {
            throw new Error('Formato de contas inválido.');
        }

        contas = data.contas;
        renderContas();

        return contas;

    } catch (error) {
        console.error('Erro ao carregar contas:', error);

        if (tbody) {
            tbody.innerHTML = `
                <tr>
                    <td colspan="5" style="text-align:center;padding:24px">
                        Não foi possível carregar as contas.
                    </td>
                </tr>
            `;
        }

        toast(error.message || 'Erro ao carregar contas.', 'danger');
        throw error;
    }
}

// ══════════════════════════════════
// NAVEGAÇÃO ENTRE PÁGINAS
// ══════════════════════════════════

const pageLabels = {
    dashboard: 'Dashboard',
    funcionarios: 'Funcionários',
    contas: 'Gestão de Contas',
    presencas: 'Presenças',
    relatorio: 'Relatório'
};

const pageCrumbs = {
    dashboard: 'Visão geral do sistema',
    funcionarios: 'Gerir funcionários',
    contas: 'Gerir contas e acessos dos funcionários',
    presencas: 'Registar e listar presenças',
    relatorio: 'Análise de dados'
};

async function showPage(id, link) {
    if (!pageLabels[id] || !pageCrumbs[id]) {
        console.error('Página desconhecida:', id);
        return;
    }

    document.querySelectorAll('.page').forEach(page => {
        page.classList.remove('active');
    });

    const targetPage = document.getElementById('page-' + id);

    if (!targetPage) {
        console.error('Elemento da página não encontrado:', id);
        return;
    }

    targetPage.classList.add('active');

    document.querySelectorAll('nav a').forEach(anchor => {
        anchor.classList.remove('active');
    });

    if (link) {
        link.classList.add('active');
    }

    document.getElementById('pageTitle').textContent = pageLabels[id];
    document.getElementById('pageCrumb').textContent = pageCrumbs[id];

    const btn = document.getElementById('topActionBtn');

    if (btn) {
        btn.style.display = id === 'funcionarios' ? '' : 'none';
    }

    try {
        if (id === 'dashboard') {
            await carregarFuncionarios();
            await carregarPresencas();
            renderDash();
        }

        if (id === 'funcionarios') {
            await carregarFuncionarios();
            renderTable();
        }

        if (id === 'contas') {
            await carregarContas();
        }

        if (id === 'presencas') {
            await carregarFuncionarios();
            await carregarPresencas();
            renderPresencas();
        }

        if (id === 'relatorio') {
            await carregarFuncionarios();
            await carregarPresencas();
            renderRelatorio();
        }

    } catch (error) {
        console.error('Erro ao atualizar página:', error);
    }
}

// ══════════════════════════════════
// TOAST — NOTIFICAÇÕES
// ══════════════════════════════════

function toast(msg, type = 'success') {
    clearTimeout(toastTimer);

    const el = document.getElementById('toast');
    const dot = document.getElementById('toast-dot');
    const txt = document.getElementById('toast-msg');

    if (!el || !dot || !txt) {
        console.warn('Elementos de notificação não encontrados:', msg);
        return;
    }

    dot.style.background =
        type === 'success' ? 'var(--success)' :
        type === 'danger' ? 'var(--danger)' :
        'var(--gold)';

    txt.textContent = msg;

    el.classList.add('show');

    toastTimer = setTimeout(() => {
        el.classList.remove('show');
    }, 3200);
}

// ══════════════════════════════════
// MODAL — FUNCIONÁRIOS
// ══════════════════════════════════

function openModal(mode, id = null) {
    editingId = id;

    clearErrors();

    document.getElementById('modalTitle').textContent =
        id ? 'Editar Funcionário' : 'Cadastrar Funcionário';

    document.getElementById('btnSalvarLabel').textContent =
        id ? 'Actualizar' : 'Cadastrar';

    if (id !== null) {
        const funcionario = funcionarios.find(f => f.id === id);

        if (!funcionario) {
            toast('Funcionário não encontrado.', 'danger');
            return;
        }

        document.getElementById('f-nome').value = funcionario.nome ?? '';
        document.getElementById('f-bi').value = funcionario.bi ?? '';
        document.getElementById('f-cargo').value = funcionario.cargo ?? '';
        document.getElementById('f-salario').value = funcionario.salario ?? '';
        document.getElementById('f-telefone').value = funcionario.telefone ?? '';
        document.getElementById('f-turno').value = funcionario.turno ?? 'Manhã';

        document.getElementById('f-bi').disabled = true;

    } else {
        [
            'f-nome',
            'f-bi',
            'f-cargo',
            'f-salario',
            'f-telefone'
        ].forEach(fieldId => {
            document.getElementById(fieldId).value = '';
        });

        document.getElementById('f-turno').value = 'Manhã';
        document.getElementById('f-bi').disabled = false;
    }

    document.getElementById('modalOverlay').classList.add('open');
}

function closeModal() {
    document.getElementById('modalOverlay').classList.remove('open');

    editingId = null;

    document.getElementById('f-bi').disabled = false;
}

function closeModalOut(event) {
    if (event.target === document.getElementById('modalOverlay')) {
        closeModal();
    }
}

// ══════════════════════════════════
// VALIDAÇÃO — FUNCIONÁRIOS
// ══════════════════════════════════

function clearErrors() {
    ['nome', 'bi', 'cargo', 'salario', 'telefone'].forEach(field => {
        const errorElement = document.getElementById('e-' + field);
        const inputElement = document.getElementById('f-' + field);

        if (errorElement) {
            errorElement.classList.remove('show');
        }

        if (inputElement) {
            inputElement.classList.remove('err');
        }
    });
}

function showError(field, message) {
    const errorElement = document.getElementById('e-' + field);
    const inputElement = document.getElementById('f-' + field);

    if (errorElement) {
        errorElement.textContent = message;
        errorElement.classList.add('show');
    }

    if (inputElement) {
        inputElement.classList.add('err');
    }
}

// ══════════════════════════════════
// CRUD — SALVAR FUNCIONÁRIO
// ══════════════════════════════════

async function salvarFuncionario() {
    clearErrors();

    let valid = true;

    const nome = document.getElementById('f-nome').value.trim();
    const bi = document.getElementById('f-bi').value.trim().toUpperCase();
    const cargo = document.getElementById('f-cargo').value.trim();
    const salario = parseFloat(document.getElementById('f-salario').value);
    const telefone = document.getElementById('f-telefone').value.trim();
    const turno = document.getElementById('f-turno').value;

    if (!nome) {
        showError('nome', 'Campo obrigatório');
        valid = false;
    }

    if (!cargo) {
        showError('cargo', 'Campo obrigatório');
        valid = false;
    }

    if (!Number.isFinite(salario) || salario < 100000) {
        showError('salario', 'Salário mínimo é 100.000 Kz');
        valid = false;
    }

    if (!/^[29][0-9]{8}$/.test(telefone)) {
        showError(
            'telefone',
            'Número inválido (9 dígitos, inicia com 2 ou 9)'
        );

        valid = false;
    }

    if (
        editingId === null &&
        !/^[0-9]{9}[A-Z]{2}[0-9]{3}$/.test(bi)
    ) {
        showError('bi', 'BI inválido. Ex: 003456789LA042');
        valid = false;
    }

    if (valid) {
        const duplicatePhone = funcionarios.find(
            funcionario =>
                funcionario.telefone === telefone &&
                funcionario.id !== editingId
        );

        if (duplicatePhone) {
            showError('telefone', 'Este número já está registado.');
            valid = false;
        }
    }

    if (!valid) {
        return;
    }

    const dados = {
        nome,
        bi,
        cargo,
        salario,
        telefone,
        turno
    };

    try {
        const isEditing = editingId !== null;

        const endpoint = isEditing
            ? `/funcionarios/${editingId}`
            : '/funcionarios';

        const response = await apiFetch(endpoint, {
            method: isEditing ? 'PUT' : 'POST',
            body: JSON.stringify(dados)
        });

        toast(
            isEditing
                ? 'Funcionário actualizado!'
                : 'Funcionário cadastrado!'
        );

        closeModal();

        await carregarFuncionarios();

        renderTable();
        renderDash();

    } catch (error) {
        console.error('Erro ao guardar funcionário:', error);

        toast(
            error.message || 'Erro ao guardar funcionário.',
            'danger'
        );
    }
}

// ══════════════════════════════════
// CRUD — REMOVER FUNCIONÁRIO
// ══════════════════════════════════

function removerFuncionario(id) {
    const funcionario = funcionarios.find(f => f.id === id);

    if (!funcionario) {
        toast('Funcionário não encontrado.', 'danger');
        return;
    }

    abrirConfirmDelete(id, funcionario.nome);
}

function abrirConfirmDelete(id, nome) {
    document.getElementById('confirmNome').textContent = nome;

    document.getElementById('confirmOverlay').dataset.id = id;

    document.getElementById('confirmOverlay').classList.add('open');
}

function fecharConfirmDelete() {
    document.getElementById('confirmOverlay').classList.remove('open');
}

async function confirmarDelete() {
    const id = Number(
        document.getElementById('confirmOverlay').dataset.id
    );

    if (!Number.isSafeInteger(id) || id <= 0) {
        toast('Identificador de funcionário inválido.', 'danger');
        return;
    }

    fecharConfirmDelete();

    try {
        await apiFetch(`/funcionarios/${id}`, {
            method: 'DELETE'
        });

        toast('Funcionário removido.', 'success');

        await carregarFuncionarios();

        renderTable();
        renderDash();

    } catch (error) {
        console.error('Erro ao remover funcionário:', error);

        toast(
            error.message || 'Erro ao remover funcionário.',
            'danger'
        );
    }
}

// ══════════════════════════════════
// RENDER — GESTÃO DE CONTAS
// ══════════════════════════════════

function renderContas() {
    const tbody = document.getElementById('contas-tbody');

    if (!tbody) return;

    if (!contas.length) {
        tbody.innerHTML = `
            <tr>
                <td colspan="5" style="text-align:center;padding:32px;color:var(--muted)">
                    Nenhuma conta ou funcionário encontrado.
                </td>
            </tr>
        `;
        return;
    }

    const estados = {
        ACTIVA: {
            texto: 'Activa',
            classe: 'badge-green'
        },
        PENDENTE: {
            texto: 'Pendente',
            classe: 'badge-gold'
        },
        INACTIVA: {
            texto: 'Inactiva',
            classe: 'badge-red'
        },
        SEM_CONTA: {
            texto: 'Sem conta',
            classe: 'badge-gold'
        }
    };

    tbody.innerHTML = contas.map((conta, index) => {
        const estado = estados[conta.estado] || {
            texto: 'Desconhecido',
            classe: 'badge-gold'
        };

        let accao = `
            <span style="color:var(--muted);font-size:12px">
                Sem acção disponível
            </span>
        `;

        if (['SEM_CONTA', 'INACTIVA', 'PENDENTE'].includes(conta.estado)) {
            accao = `
                <button
                    class="btn btn-ghost"
                    type="button"
                    onclick="prepararEmissaoCodigo(${index})"
                    style="font-size:12px;padding:7px 10px"
                >
                    ${conta.estado === 'PENDENTE'
                        ? 'Substituir código'
                        : 'Emitir código'}
                </button>
            `;
        } else if (conta.estado === 'ACTIVA') {
            accao = `
                <span style="color:var(--success);font-size:12px">
                    Conta activa
                </span>
            `;
        }

        return `
            <tr>
                <td>
                    <span class="badge badge-gold">
                        #${escapeHTML(conta.idFuncionario)}
                    </span>
                </td>

                <td>
                    <strong>
                        ${escapeHTML(conta.nomeFuncionario || '—')}
                    </strong>
                </td>

                <td>${escapeHTML(conta.usuario || '—')}</td>

                <td>
                    <span class="badge ${estado.classe}">
                        ${estado.texto}
                    </span>
                </td>

                <td>${accao}</td>
            </tr>
        `;
    }).join('');
}

// ══════════════════════════════════
// EMISSÃO DE CÓDIGOS DE ACTIVAÇÃO
// ══════════════════════════════════

function prepararEmissaoCodigo(index) {
    const conta = contas[index];

    if (!conta || !conta.uuidFuncionario) {
        toast('Não foi possível identificar esta conta.', 'danger');
        return;
    }

    if (!['SEM_CONTA', 'INACTIVA', 'PENDENTE'].includes(conta.estado)) {
        toast('Esta conta não permite emissão de código.', 'danger');
        return;
    }

    contaPendenteEmissao = {
        uuidFuncionario: conta.uuidFuncionario,
        nomeFuncionario: conta.nomeFuncionario || 'Funcionário',
        estado: conta.estado
    };

    const mensagem = document.getElementById('confirmCodigoMensagem');

    if (conta.estado === 'PENDENTE') {
        mensagem.textContent =
            `Já existe um código pendente para ${contaPendenteEmissao.nomeFuncionario}. ` +
            'Se continuares, o código anterior será invalidado e será emitido um novo.';
    } else {
        mensagem.textContent =
            `Confirma a emissão de um código de activação para ${contaPendenteEmissao.nomeFuncionario}?`;
    }

    document.getElementById('confirmCodigoOverlay')
        .classList.add('open');
}

function fecharConfirmCodigo() {
    document.getElementById('confirmCodigoOverlay')
        .classList.remove('open');

    contaPendenteEmissao = null;
}

async function confirmarEmissaoCodigo() {
    if (!contaPendenteEmissao) {
        toast('Nenhuma conta seleccionada.', 'danger');
        return;
    }

    const contaSelecionada = contaPendenteEmissao;

    fecharConfirmCodigo();

    try {
        const response = await apiFetch('/auth/ativacoes', {
            method: 'POST',
            body: JSON.stringify({
                uuidFuncionario: contaSelecionada.uuidFuncionario
            })
        });

        const data = await response.json();

        if (!data || typeof data.codigo !== 'string' || !data.codigo.trim()) {
            throw new Error('A API não devolveu um código válido.');
        }

        const codigo = data.codigo;

        // Actualizar a listagem sem perder o código já recebido.
        try {
            await carregarContas();
        } catch {
            toast('Código emitido, mas não foi possível actualizar a listagem.', 'warn');
        }

        document.getElementById('codigoEmitidoTexto').textContent = codigo;

        document.getElementById('codigoEmitidoOverlay')
            .classList.add('open');

        toast('Código de activação emitido com sucesso.', 'success');

    } catch (error) {
        console.error('Erro ao emitir código de activação:', error);

        toast(
            error.message || 'Não foi possível emitir o código.',
            'danger'
        );
    }
}

async function copiarCodigoAtivacao() {
    const elemento = document.getElementById('codigoEmitidoTexto');
    const codigo = elemento?.textContent || '';

    if (!codigo) {
        toast('Não existe código para copiar.', 'danger');
        return;
    }

    try {
        await navigator.clipboard.writeText(codigo);
        toast('Código copiado com sucesso.', 'success');

    } catch {
        toast(
            'Não foi possível copiar automaticamente. Selecciona o código manualmente.',
            'danger'
        );
    }
}

function fecharCodigoEmitido() {
    document.getElementById('codigoEmitidoOverlay')
        .classList.remove('open');

    // Limpar o código apresentado no DOM.
    document.getElementById('codigoEmitidoTexto').textContent = '';
}


// ══════════════════════════════════
// RENDER TABLE — FUNCIONÁRIOS
// ══════════════════════════════════

function renderTable() {
    const query = (
        document.getElementById('searchInput')?.value || ''
    ).toLowerCase();

    const list = funcionarios.filter(f =>
        String(f.nome ?? '').toLowerCase().includes(query) ||
        String(f.cargo ?? '').toLowerCase().includes(query) ||
        String(f.bi ?? '').toLowerCase().includes(query) ||
        String(f.id).includes(query)
    );

    const tbody = document.getElementById('func-tbody');

    if (!tbody) return;

    if (!list.length) {
        tbody.innerHTML = `
            <tr>
                <td colspan="8">
                    <div class="empty-state">
                        <svg viewBox="0 0 24 24">
                            <path d="M17 21v-2a4 4 0 00-4-4H5a4 4 0 00-4 4v2"/>
                            <circle cx="9" cy="7" r="4"/>
                        </svg>
                        <p>Nenhum funcionário encontrado</p>
                    </div>
                </td>
            </tr>
        `;

        return;
    }

    tbody.innerHTML = list.map(f => `
        <tr>
            <td>
                <span class="badge badge-gold">#${escapeHTML(f.id)}</span>
            </td>

            <td>
                <strong>${escapeHTML(f.nome)}</strong>
            </td>

            <td style="color:var(--muted);font-family:monospace;font-size:12px">
                ${escapeHTML(f.bi || '—')}
            </td>

            <td>${escapeHTML(f.cargo)}</td>

            <td>
                <span class="badge badge-green">
                    ${escapeHTML(f.turno)}
                </span>
            </td>

            <td>
                ${Number(f.salario || 0).toLocaleString('pt-AO')} Kz
            </td>

            <td style="color:var(--muted)">
                ${escapeHTML(f.telefone || '—')}
            </td>

            <td>
                <div class="row-actions">

                    <button
                        class="icon-btn edit"
                        title="Editar"
                        onclick="openModal('edit', ${Number(f.id)})"
                    >
                        <svg viewBox="0 0 24 24">
                            <path d="M11 4H4a2 2 0 00-2 2v14a2 2 0 002 2h14a2 2 0 002-2v-7"/>
                            <path d="M18.5 2.5a2.121 2.121 0 013 3L12 15l-4 1 1-4 9.5-9.5z"/>
                        </svg>
                    </button>

                    <button
                        class="icon-btn del"
                        title="Remover"
                        onclick="removerFuncionario(${Number(f.id)})"
                    >
                        <svg viewBox="0 0 24 24">
                            <polyline points="3 6 5 6 21 6"/>
                            <path d="M19 6l-1 14a2 2 0 01-2 2H8a2 2 0 01-2-2L5 6"/>
                            <path d="M10 11v6M14 11v6"/>
                            <path d="M9 6V4h6v2"/>
                        </svg>
                    </button>

                </div>
            </td>
        </tr>
    `).join('');
}

// ══════════════════════════════════
// DASHBOARD — VISÃO GERAL
// ══════════════════════════════════

function renderDash() {
    const total = funcionarios.length;

    const presente = presencas.filter(
        p => p.estado === 'Presente'
    ).length;

    const faltosos = presencas.filter(
        p => p.estado === 'Faltou'
    ).length;

    const salarioTotal = funcionarios.reduce(
        (sum, f) => sum + (Number(f.salario) || 0),
        0
    );

    document.getElementById('sc-total').textContent = total;

    document.getElementById('sc-presentes').textContent = presente;

    document.getElementById('sc-faltosos').textContent = faltosos;

    document.getElementById('sc-salario').textContent =
        (salarioTotal / 1000).toFixed(0) + 'K';

    const tbody = document.getElementById('dash-tbody');

    if (!tbody) return;

    const list = [...funcionarios].slice(-5).reverse();

    if (!list.length) {
        tbody.innerHTML = `
            <tr>
                <td colspan="5" style="text-align:center;padding:32px;color:var(--muted)">
                    Nenhum funcionário cadastrado
                </td>
            </tr>
        `;

        return;
    }

    tbody.innerHTML = list.map(f => `
        <tr>
            <td>
                <span class="badge badge-gold">#${escapeHTML(f.id)}</span>
            </td>

            <td>
                <strong>${escapeHTML(f.nome)}</strong>
            </td>

            <td>${escapeHTML(f.cargo)}</td>

            <td>
                <span class="badge badge-green">
                    ${escapeHTML(f.turno)}
                </span>
            </td>

            <td>
                ${Number(f.salario || 0).toLocaleString('pt-AO')} Kz
            </td>
        </tr>
    `).join('');
}

// ══════════════════════════════════
// PRESENÇAS — REGISTAR
// ══════════════════════════════════

async function registrarPresenca() {
    const idValue = document.getElementById('pres-id').value.trim();

    const estado = document.getElementById('pres-estado').value;

    if (!idValue) {
        toast('Insira o ID do funcionário.', 'danger');
        return;
    }

    const id = Number(idValue);

    if (!Number.isSafeInteger(id) || id <= 0) {
        toast('ID inválido.', 'danger');
        return;
    }

    const funcionario = funcionarios.find(f => f.id === id);

    if (!funcionario) {
        toast(
            'Funcionário não encontrado com o ID ' + id + '.',
            'danger'
        );

        return;
    }

    if (!['Presente', 'Faltou'].includes(estado)) {
        toast('Estado de presença inválido.', 'danger');
        return;
    }

    try {
        await apiFetch('/presencas', {
            method: 'POST',
            body: JSON.stringify({
                idFuncionario: funcionario.id,
                nomeFuncionario: funcionario.nome,
                estado
            })
        });

        toast(
            'Presença registada: ' +
            funcionario.nome + ' — ' + estado
        );

        document.getElementById('pres-id').value = '';

        await carregarPresencas();

        renderPresencas();
        renderDash();

    } catch (error) {
        console.error('Erro ao registar presença:', error);

        toast(
            error.message || 'Erro ao registar presença.',
            'danger'
        );
    }
}

// ══════════════════════════════════
// PRESENÇAS — RENDERIZAÇÃO
// ══════════════════════════════════

function renderPresencas() {
    const grid = document.getElementById('pres-grid');

    if (!grid) return;

    if (!presencas.length) {
        grid.innerHTML = `
            <div style="grid-column:1/-1;text-align:center;padding:40px;color:var(--muted)">
                Nenhuma presença registada
            </div>
        `;

        return;
    }

    grid.innerHTML = [...presencas].reverse().map(p => {
        const isPresent = p.estado === 'Presente';

        const color = isPresent
            ? 'var(--success)'
            : 'var(--danger)';

        const nome = p.nomeFuncionario || 'Desconhecido';

        const initials = String(nome)
            .split(' ')
            .filter(Boolean)
            .map(word => word[0])
            .slice(0, 2)
            .join('')
            .toUpperCase();

        let dataFormatada = '';

        if (p.dataHora) {
            const date = new Date(p.dataHora);

            if (!Number.isNaN(date.getTime())) {
                dataFormatada = date.toLocaleString('pt-PT');
            }
        }

        return `
            <div class="presence-card">

                <div
                    class="p-avatar"
                    style="background:${color}"
                >
                    ${escapeHTML(initials)}
                </div>

                <div class="p-info">

                    <strong>${escapeHTML(nome)}</strong>

                    <span>ID #${escapeHTML(p.idFuncionario)}</span>
                    <br/>

                    ${
                        dataFormatada
                            ? `
                                <span style="font-size:11px;color:var(--muted)">
                                    ${escapeHTML(dataFormatada)}
                                </span>
                                <br/>
                            `
                            : ''
                    }

                    <span
                        class="badge ${isPresent ? 'badge-green' : 'badge-red'}"
                        style="margin-top:4px"
                    >
                        ${escapeHTML(p.estado)}
                    </span>

                </div>
            </div>
        `;
    }).join('');
}

// ══════════════════════════════════
// LIMPAR HISTÓRICO DE PRESENÇAS
// ══════════════════════════════════

function abrirConfirmLimpar() {
    document.getElementById('confirmLimparOverlay')
        .classList.add('open');
}

function fecharConfirmLimpar() {
    document.getElementById('confirmLimparOverlay')
        .classList.remove('open');
}

async function confirmarLimparHistorico() {
    fecharConfirmLimpar();

    try {
        await apiFetch('/presencas', {
            method: 'DELETE'
        });

        presencas = [];

        renderPresencas();
        renderDash();

        toast(
            'Histórico eliminado permanentemente.',
            'danger'
        );

    } catch (error) {
        console.error('Erro ao limpar histórico:', error);

        toast(
            error.message || 'Erro ao limpar histórico.',
            'danger'
        );
    }
}

// ══════════════════════════════════
// RELATÓRIO — ANÁLISE DE DADOS
// ══════════════════════════════════

function renderRelatorio() {
    const total = funcionarios.length;

    const salarioTotal = funcionarios.reduce(
        (sum, f) => sum + (Number(f.salario) || 0),
        0
    );

    const presente = presencas.filter(
        p => p.estado === 'Presente'
    ).length;

    const faltosos = presencas.filter(
        p => p.estado === 'Faltou'
    ).length;

    // Distribuição por cargo

    const cargos = {};

    funcionarios.forEach(f => {
        cargos[f.cargo] = (cargos[f.cargo] || 0) + 1;
    });

    const cargoRows = Object.entries(cargos).map(([cargo, quantidade]) => `
        <tr>
            <td>${escapeHTML(cargo)}</td>

            <td>
                <span class="badge badge-gold">
                    ${quantidade}
                </span>
            </td>
        </tr>
    `).join('') || `
        <tr>
            <td colspan="2" style="color:var(--muted);text-align:center;padding:20px">
                Sem dados
            </td>
        </tr>
    `;

    // Distribuição por turno

    const turnos = {};

    funcionarios.forEach(f => {
        turnos[f.turno] = (turnos[f.turno] || 0) + 1;
    });

    const turnoRows = Object.entries(turnos).map(([turno, quantidade]) => `
        <tr>
            <td>${escapeHTML(turno)}</td>

            <td>
                <span class="badge badge-green">
                    ${quantidade}
                </span>
            </td>
        </tr>
    `).join('') || `
        <tr>
            <td colspan="2" style="color:var(--muted);text-align:center;padding:20px">
                Sem dados
            </td>
        </tr>
    `;

    document.getElementById('rel-grid').innerHTML = `

        <div class="panel">

            <div class="panel-head">
                <h2>Resumo Geral</h2>
            </div>

            <div style="padding:24px;display:flex;flex-direction:column;gap:16px">

                ${relItem(
                    'Total de Funcionários',
                    total,
                    'var(--gold)'
                )}

                ${relItem(
                    'Total Salarial',
                    salarioTotal.toLocaleString('pt-AO') + ' Kz',
                    'var(--warn)'
                )}

                ${relItem(
                    'Presenças Registadas',
                    presente + faltosos,
                    'var(--text)'
                )}

                ${relItem(
                    'Presentes',
                    presente,
                    'var(--success)'
                )}

                ${relItem(
                    'Faltosos',
                    faltosos,
                    'var(--danger)'
                )}

                ${relItem(
                    'Média Salarial',
                    total
                        ? Math.round(salarioTotal / total)
                            .toLocaleString('pt-AO') + ' Kz'
                        : '0 Kz',
                    'var(--muted)'
                )}

            </div>
        </div>

        <div style="display:flex;flex-direction:column;gap:24px">

            <div class="panel">

                <div class="panel-head">
                    <h2>Funcionários por Cargo</h2>
                </div>

                <div class="table-wrap">
                    <table>
                        <thead>
                            <tr>
                                <th>Cargo</th>
                                <th>Total</th>
                            </tr>
                        </thead>

                        <tbody>
                            ${cargoRows}
                        </tbody>
                    </table>
                </div>

            </div>

            <div class="panel">

                <div class="panel-head">
                    <h2>Distribuição por Turno</h2>
                </div>

                <div class="table-wrap">
                    <table>
                        <thead>
                            <tr>
                                <th>Turno</th>
                                <th>Total</th>
                            </tr>
                        </thead>

                        <tbody>
                            ${turnoRows}
                        </tbody>
                    </table>
                </div>

            </div>

        </div>
    `;
}

// ══════════════════════════════════
// RELATÓRIO — ITEM
// ══════════════════════════════════

function relItem(label, value, color) {
    return `
        <div style="display:flex;justify-content:space-between;align-items:center;padding-bottom:12px;border-bottom:1px solid var(--border)">

            <span style="font-size:13px;color:var(--muted)">
                ${escapeHTML(label)}
            </span>

            <strong style="color:${color};font-size:15px">
                ${escapeHTML(value)}
            </strong>

        </div>
    `;
}

// ══════════════════════════════════
// EXPORTAR RELATÓRIO PDF
// ══════════════════════════════════


async function exportarPDF() {
    let url = null;

    try {
        toast('A gerar PDF...', 'gold');

        const response = await apiFetch('/relatorio/pdf');

        const contentType = response.headers.get('Content-Type') || '';

        if (!contentType.includes('application/pdf')) {
            throw new Error('O servidor não devolveu um ficheiro PDF válido.');
        }

        const blob = await response.blob();

        if (blob.size === 0) {
            throw new Error('O PDF recebido está vazio.');
        }

        // Confirma a assinatura do ficheiro PDF.
        const assinatura = await blob.slice(0, 5).text();

        if (assinatura !== '%PDF-') {
            throw new Error('O conteúdo recebido não corresponde a um PDF válido.');
        }

        url = window.URL.createObjectURL(blob);

        const link = document.createElement('a');

        link.href = url;
        link.download = 'relatorio_hotel.pdf';
        link.style.display = 'none';

        document.body.appendChild(link);
        link.click();
        link.remove();

        // Dá tempo ao navegador para processar o download.
        setTimeout(() => {
            window.URL.revokeObjectURL(url);
        }, 1000);

        toast('PDF exportado com sucesso!');

    } catch (error) {
        console.error('Erro ao exportar PDF:', error);

        if (url) {
            window.URL.revokeObjectURL(url);
        }

        toast(
            error.message || 'Erro ao gerar PDF.',
            'danger'
        );
    }
}


// ══════════════════════════════════
// LOGOUT
// ══════════════════════════════════

async function logout() {
    const token = sessionStorage.getItem('token');


    try {
        if (token) {
            const response = await fetch(
                'http://localhost:8080/api/auth/logout',
                {
                    method: 'POST',
                    headers: {
                        'Authorization': `Bearer ${token}`,
                        'Accept': 'application/json'
                    },
                    cache: 'no-store'
                }
            );
if (!response.ok && response.status !== 401) {
                console.error(
                    'Falha ao terminar sessão no servidor. HTTP:',
                    response.status
                );
            }
        }

    } catch (error) {
        console.error(
            'Erro ao terminar sessão no servidor:',
            error
        );

    } finally {
        clearAuthSession();
        sessionStorage.removeItem('perfil');

          document.body.style.opacity = '0';
        document.body.style.transition = 'opacity .3s';
         setTimeout(() => {
            window.location.replace('index.html');
        }, 300);
    }
}
// ══════════════════════════════════
// INICIALIZAÇÃO DO DASHBOARD
// ══════════════════════════════════

async function init() {
    if (!verificarAuth()) {
        return;
    }

    try {
        await carregarFuncionarios();
        await carregarPresencas();

        renderDash();

    } catch (error) {
        console.error('Erro ao inicializar Dashboard:', error);
    }
}

init();

// ══════════════════════════════════
// EVENTOS GLOBAIS
// ══════════════════════════════════

document.addEventListener('keydown', event => {
    if (event.key === 'Escape') {
        closeModal();
        fecharConfirmDelete();
        fecharConfirmLimpar();
    }
})