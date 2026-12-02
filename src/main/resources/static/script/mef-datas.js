(() => {
  const hoje = () => new Intl.DateTimeFormat('sv-SE', {timeZone:'America/Sao_Paulo', year:'numeric', month:'2-digit', day:'2-digit'}).format(new Date());
  window.MefDatas = {hoje, passada: valor => Boolean(valor && valor < hoje())};
  const atualizar = () => document.querySelectorAll('#task-deadline, #new-event-date').forEach(campo => {campo.min = hoje();});
  document.addEventListener('DOMContentLoaded', atualizar);
  document.addEventListener('focusin', atualizar);
})();
