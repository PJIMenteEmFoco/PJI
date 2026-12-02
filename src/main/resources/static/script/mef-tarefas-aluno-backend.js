/* Lista atividades reais com o visual original; sem demonstrações do localStorage. */
(() => {
  'use strict';
  const rows=document.querySelectorAll('.task-section .cards-grid-row');
  const delivered=document.querySelector('#delivered-grid');
  if(rows.length<2||!delivered)return;
  const toggle=document.querySelector('#toggle-delivered-btn');
  toggle?.addEventListener('click',()=>{
    const aberto=delivered.classList.toggle('open');
    toggle.classList.toggle('open',aberto);
    toggle.setAttribute('aria-expanded',String(aberto));
    delivered.inert=!aberto;
  });
  const esc=v=>String(v??'').replace(/[&<>"']/g,c=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]));
  const tipo={QUIZ:'Quiz',JOGO_DA_MEMORIA:'Jogo da Memória',CRUZADINHA:'Palavras Cruzadas',LEITURA_GUIADA:'Leitura Guiada'};
  const fmt=d=>{if(!d)return 'Sem prazo';const parts=d.split('-');return `${parts[2]}/${parts[1]}/${parts[0]}`;};
  function card(t,s){
    const status=s==='concluida'?'delivered':s==='atrasada'?'overdue':'pending';
    const header=s==='concluida'?'CONCLUÍDA':s==='atrasada'?'ATRASADA':'ENTREGA';
    const href=s==='concluida'
      ? `/aluno/desempenho?tentativaId=${encodeURIComponent(t.tentativaId)}`
      : `/aluno/tarefas/${encodeURIComponent(t.id)}/executar`;
    const acao=s==='concluida'?'<span>Ver resultado</span>':'';
    const art={QUIZ:'quiz',JOGO_DA_MEMORIA:'memoria',CRUZADINHA:'cruzadas',LEITURA_GUIADA:'leitura'}[t.tipo];
    return `<a href="${href}" class="task-card dashboard-activity-card mef-list-activity ${status}" data-title="${esc(t.titulo)}" data-tag="${esc(tipo[t.tipo]||t.tipo)}"><div class="task-card-header"><span class="task-type-tag">${esc(tipo[t.tipo]||t.tipo)}</span><span class="mef-card-status">${header}<span class="task-status-dot ${status==='delivered'?'active':'pending'}"></span></span></div>${art?`<img class="activity-visual" src="/img/atividade-${art}.svg" alt="" loading="lazy">`:''}<h3 class="task-card-title">${esc(t.titulo)}</h3><div class="task-card-meta"><p>Prazo: ${esc(fmt(t.prazo))}</p></div>${acao}</a>`;
  }
  fetch('/aluno/tarefas/dados',{credentials:'same-origin',headers:{'Accept':'application/json'}})
    .then(r=>{if(!r.ok)throw Error(`HTTP ${r.status}`);return r.json();})
    .then(tasks=>{
      const by=s=>tasks.filter(t=>t.situacao===s).map(t=>card(t,s)).join('')||'<p class="mef-empty-standard">Nenhuma atividade nesta categoria.</p>';
      rows[0].innerHTML=by('pendente');rows[1].innerHTML=by('atrasada');delivered.innerHTML=by('concluida');
    })
    .catch(()=>{rows[0].innerHTML='<p class="mef-empty-standard">Não foi possível carregar suas atividades. Atualize a página.</p>';rows[1].innerHTML='';delivered.innerHTML='';});
})();
