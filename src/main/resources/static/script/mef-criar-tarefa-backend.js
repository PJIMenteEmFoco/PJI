/* Ponte com Spring Boot para a tela de criação, sem alterar os JS definitivos do ZIP. */
(() => {
  'use strict';
  const $=(selector,root=document)=>root.querySelector(selector);
  const $$=(selector,root=document)=>[...root.querySelectorAll(selector)];
  const ui=window.MEFUI, esc=ui.esc;
  const query=new URLSearchParams(location.search);
  const names={quiz:'Quiz',memoria:'Jogo da Memória',cruzadas:'Palavras Cruzadas',leitura:'Leitura Guiada'};
  const db=()=>MEF.load(); // utilizado somente se o usuário escolher 'Preencher com exemplo'.
  const option=(value,label,selected=false)=>`<option value="${esc(value)}" ${selected?'selected':''}>${esc(label)}</option>`;
  const alertError=(error)=>ui.message(error,$('.create-task-container')||$('main'));
  function common(){
    const sidebar=$('#sidebar'),toggle=$('#toggle-btn');
    toggle?.addEventListener('click',()=>sidebar?.classList.toggle('expanded'));
    $('#btn-open-logout')?.addEventListener('click',event=>{event.preventDefault();$('#logout-modal')?.classList.add('active');});
    $('#btn-cancel-logout')?.addEventListener('click',()=>$('#logout-modal')?.classList.remove('active'));
    $('#btn-confirm-logout')?.addEventListener('click',()=>$('#mef-logout-form')?.requestSubmit());
    $$('.modal-overlay').forEach(modal=>modal.addEventListener('click',event=>{if(event.target===modal)modal.classList.remove('active');}));
    document.addEventListener('keydown',event=>{if(event.key==='Escape')$$('.modal-overlay.active').forEach(modal=>modal.classList.remove('active'));});
    window.lucide?.createIcons();
  }
  function editor(){
    // Na edição de rascunho o GET é carregado do banco antes de montar os controles.
    let task=null;
    const aliases={'hq':'leitura','leitura-guiada':'leitura','caca-palavras':'cruzadas'};
    const type=aliases[query.get('tipo')]||query.get('tipo');
    let rascunhoId=document.body.dataset.taskLoadUrl?.match(/\/tarefas\/(\d+)\/dados/)?.[1];
    let tipoPersistido=null;
    let arquivoPdf=null;
    let ocupado=false;
    const tarefasUrl=document.body.dataset.taskReturnUrl||'/professor/tarefas';
    let model=task?structuredClone(task):{id:MEF.id(),titulo:'',instrucoes:'',prazo:$('#task-deadline').value,tipo:names[type]?type:'quiz',alunos:$$('.chk-student:checked').map(input=>input.value),perguntas:[{pergunta:'',opcoes:['',''],correta:0}],pares:[{termo:'',significado:''},{termo:'',significado:''}],palavras:[{palavra:'',dica:''},{palavra:'',dica:''}],trechos:['']};
    model.perguntas||=[{pergunta:'',opcoes:['',''],correta:0}];model.pares||=[{termo:'',significado:''},{termo:'',significado:''}];model.palavras||=[{palavra:'',dica:''},{palavra:'',dica:''}];model.trechos||=[''];
    model.perguntasAbertas=[];
    $('#task-title').value=model.titulo;$('#task-instructions').value=model.instrucoes;$('#task-deadline').value=model.prazo||'';
    if(task){$('.page-title').textContent='Editar Tarefa';$('#btn-submit-task').textContent='Salvar Alterações';}
    const roster=$('.students-list-box'); // Alunos chegam do Thymeleaf; não substituir por dados do localStorage.
    $('#search-student').oninput=e=>{$$('.student-item',roster).forEach(row=>row.hidden=!MEF.norm(row.textContent).includes(MEF.norm(e.target.value)));};
    const content=$('#questions-container'),typeCard=$('.type-selector-card');typeCard.tabIndex=0;typeCard.setAttribute('role','button');typeCard.setAttribute('aria-label','Escolher formato da atividade');
    const readingStatus=document.createElement('p');
    readingStatus.setAttribute('role','status');
    content.before(readingStatus);
    const formField=(label,id,value='',area=false)=>`<div class="form-group"><label class="form-label" for="${id}">${esc(label)}</label>${area?`<textarea class="form-textarea" id="${id}">${esc(value)}</textarea>`:`<input class="form-input" id="${id}" value="${esc(value)}">`}</div>`;
    function capture(){
      model.titulo=$('#task-title').value.trim();model.instrucoes=$('#task-instructions').value.trim();model.prazo=$('#task-deadline').value;model.alunos=$$('.chk-student:checked').map(i=>i.value);
      if(model.tipo==='quiz'||model.tipo==='leitura')model.perguntas=$$('[data-qindex]',content).map((box,i)=>({pergunta:$('.question-input',box).value.trim(),opcoes:$$('.answer-input',box).map(input=>input.value.trim()),correta:Number($('input[type=radio]:checked',box)?.value??-1)}));
      if(model.tipo==='leitura'){
        model.trechos=$$('[data-reading-text]',content).map(campo=>campo.value.trim());
        model.perguntasAbertas=$$('[data-open-question]',content).map(box=>({
          trecho:Number(box.dataset.trecho),
          enunciado:$('[data-question-text]',box).value.trim(),
          respostaEsperada:$('[data-expected-answer]',box).value.trim(),
          criterios:$('[data-grading-criteria]',box).value.trim()
        }));
        model.leituraRevisada=$('#reading-reviewed').checked;
      }
      if(model.tipo==='memoria')model.pares=$$('[data-pair]').map((box,i)=>({termo:$('#term-'+i,box).value.trim(),significado:$('#meaning-'+i,box).value.trim()}));
      if(model.tipo==='cruzadas')model.palavras=$$('[data-word]').map((box,i)=>({palavra:MEF.norm($('#word-'+i,box).value),dica:$('#clue-'+i,box).value.trim()}));
    }
    function questions(){return model.perguntas.map((q,i)=>`<div class="question-box" data-qindex="${i}"><div class="question-header"><i data-lucide="grip-vertical" style="color:#557D91;"></i><input type="text" class="question-input" value="${esc(q.pergunta)}" placeholder="Digite a pergunta aqui..."><button type="button" class="btn-trash" data-remove-question="${i}" title="Excluir Pergunta"><i data-lucide="trash-2"></i></button></div><div class="answers-list">${q.opcoes.map((o,j)=>`<div class="answer-item"><input type="radio" name="correct-${i}" value="${j}" ${q.correta===j?'checked':''} title="Marcar como alternativa correta"><input type="text" class="answer-input" value="${esc(o)}" placeholder="Texto da alternativa..."><button type="button" class="btn-builder btn-builder-secondary" data-move-option="${i},${j},-1" aria-label="Mover alternativa para cima" ${j===0?'disabled':''}>↑</button><button type="button" class="btn-builder btn-builder-secondary" data-move-option="${i},${j},1" aria-label="Mover alternativa para baixo" ${j===q.opcoes.length-1?'disabled':''}>↓</button></div>`).join('')}</div><div class="builder-actions"><button type="button" class="btn-builder btn-builder-secondary" data-add-option="${i}"><i data-lucide="plus"></i> Adicionar Resposta</button><button type="button" class="btn-builder btn-builder-primary" data-add-question><i data-lucide="plus-circle"></i> Adicionar Nova Pergunta</button></div></div>`).join('');}
    function renderLeitura(){
      model.perguntasAbertas.sort((a,b)=>a.trecho-b.trecho);
      const abertasPorTrecho=(i)=>model.perguntasAbertas.map((pergunta,j)=>({pergunta,j}))
        .filter(({pergunta})=>pergunta.trecho===i);
      const campoAberto=(label,id,value,atributo)=>`<label class="form-label" for="${id}">${label}</label>
        <textarea class="form-textarea" id="${id}" ${atributo} maxlength="255" rows="2">${esc(value)}</textarea>`;
      const legadas=model.perguntas.some(p=>p.pergunta||p.opcoes.some(Boolean));
      content.innerHTML=`<section class="question-box reading-pdf-upload">
        <label class="form-label" for="reading-pdf">Anexar PDF</label>
        <input id="reading-pdf" type="file" accept="application/pdf,.pdf">
        <p class="attachment-help">PDF de até 2 MB e 20 páginas para extração. Você também pode escrever os trechos.</p>
        ${arquivoPdf?`<p>Selecionado: ${esc(arquivoPdf.name)} <button type="button" class="mef-btn" id="cancel-reading-pdf">Cancelar seleção</button></p>`:''}
        ${model.pdfAnexado?`<p><a href="${tarefasUrl}/${rascunhoId}/pdf" target="_blank" rel="noopener">Abrir PDF do rascunho</a></p>`:''}
        <button type="button" class="btn-builder btn-builder-secondary" id="extract-reading">Extrair texto do PDF</button>
      </section>
      ${model.trechos.map((trecho,i)=>`<section class="question-box">
        <label class="form-label" for="reading-text-${i}">Trecho ${i+1}</label>
        <textarea id="reading-text-${i}" class="form-textarea" data-reading-text rows="5" maxlength="2000">${esc(trecho)}</textarea>
        ${abertasPorTrecho(i).map(({pergunta,j})=>`<fieldset data-open-question data-trecho="${i}">
          <legend>Pergunta aberta</legend>
          ${campoAberto('Enunciado','reading-question-'+j,pergunta.enunciado,'data-question-text')}
          ${campoAberto('Resposta esperada','reading-expected-'+j,pergunta.respostaEsperada,'data-expected-answer')}
          ${campoAberto('Critérios de correção','reading-criteria-'+j,pergunta.criterios,'data-grading-criteria')}
          <button type="button" class="btn-builder btn-builder-secondary" data-remove-open="${j}">Remover pergunta</button>
        </fieldset>`).join('')}
        <div class="builder-actions">
          <button type="button" class="btn-builder btn-builder-primary" data-generate="${i}">Gerar 2 perguntas com Qwen</button>
          <button type="button" class="btn-builder btn-builder-secondary" data-add-open="${i}">Adicionar pergunta aberta</button>
          <button type="button" class="btn-builder btn-builder-secondary" data-remove-text="${i}">Remover trecho</button>
        </div>
      </section>`).join('')}
      <button type="button" class="btn-builder btn-builder-secondary" id="add-reading-text">Adicionar trecho</button>
      ${legadas?`<details class="question-box"><summary>Perguntas antigas de múltipla escolha</summary>
        <p>Estas perguntas ficam no rascunho. Crie perguntas abertas para usar na atividade publicada.</p>${questions()}</details>`:''}
      <div class="question-box">
        <label for="reading-reviewed"><input type="checkbox" id="reading-reviewed" ${model.leituraRevisada?'checked':''}>
          Revisei os trechos, as perguntas e os critérios de correção.</label>
      </div>`;
      const alterar=acao=>{
        capture();
        acao();
        model.leituraRevisada=false;
        render();
      };
      content.oninput=event=>{
        if(event.target.matches('[data-reading-text], [data-open-question] textarea'))$('#reading-reviewed').checked=false;
      };
      $('#reading-pdf').onchange=event=>{
        const selecionado=event.target.files[0];
        if(!selecionado)return;
        if(!selecionado.size||selecionado.size>2*1024*1024){
          event.target.value='';
          ui.toast('Selecione um PDF de até 2 MB.');
          return;
        }
        alterar(()=>{arquivoPdf=selecionado;});
      };
      $('#cancel-reading-pdf')?.addEventListener('click',()=>alterar(()=>{arquivoPdf=null;}));
      $('#add-reading-text').onclick=()=>alterar(()=>{
        if(model.trechos.length<100)model.trechos.push('');
      });
      $$('[data-remove-text]',content).forEach(botao=>botao.onclick=()=>alterar(()=>{
        const indice=Number(botao.dataset.removeText);
        model.trechos.splice(indice,1);
        model.perguntasAbertas=model.perguntasAbertas.filter(p=>p.trecho!==indice)
          .map(p=>({...p,trecho:p.trecho>indice?p.trecho-1:p.trecho}));
      }));
      $$('[data-remove-open]',content).forEach(botao=>botao.onclick=()=>alterar(()=>{
        model.perguntasAbertas.splice(Number(botao.dataset.removeOpen),1);
      }));
      $$('[data-add-open]',content).forEach(botao=>botao.onclick=()=>alterar(()=>{
        const trecho=Number(botao.dataset.addOpen);
        if(!model.trechos[trecho]){ui.toast('Preencha o trecho antes de adicionar a pergunta.');return;}
        if(model.perguntasAbertas.length>=20){ui.toast('Limite de 20 perguntas abertas.');return;}
        model.perguntasAbertas.push({trecho,enunciado:'',respostaEsperada:'',criterios:''});
      }));
      $('#extract-reading').onclick=extrairLeitura;
      $$('[data-generate]',content).forEach(botao=>botao.onclick=()=>gerarPerguntas(Number(botao.dataset.generate)));
    }
    function render(){
      content.oninput=null;
      readingStatus.textContent='';
      typeCard.innerHTML=`<i data-lucide="${{quiz:'help-circle',memoria:'layers',cruzadas:'grid',leitura:'image'}[model.tipo]}"></i><span>${model.tipo==='quiz'?'Quiz Adaptado':names[model.tipo]}</span>`;
      if(model.tipo==='quiz'){
        if(!model.perguntas.length)model.perguntas.push({pergunta:'',opcoes:['',''],correta:0});
        content.innerHTML=questions();
      }
      if(model.tipo==='leitura')renderLeitura();
      if(model.tipo==='memoria')content.innerHTML=model.pares.map((p,i)=>`<div class="question-box" data-pair="${i}">${formField('Palavra / conceito','term-'+i,p.termo)}${formField('Significado correspondente','meaning-'+i,p.significado)}<div class="builder-actions"><button class="btn-builder btn-builder-secondary" type="button" data-remove-pair="${i}">Remover Par</button></div></div>`).join('')+'<button type="button" class="btn-builder btn-builder-primary" id="add-pair">Adicionar Par</button>';
      if(model.tipo==='cruzadas')content.innerHTML=model.palavras.map((p,i)=>`<div class="question-box" data-word="${i}">${formField('Palavra (2 a 16 letras)','word-'+i,p.palavra)}${formField('Dica','clue-'+i,p.dica)}<div class="builder-actions"><button class="btn-builder btn-builder-secondary" type="button" data-remove-word="${i}">Remover Palavra</button></div></div>`).join('')+'<button type="button" class="btn-builder btn-builder-primary" id="add-word">Adicionar Palavra</button>';
      $$('[data-move-option]').forEach(b=>b.onclick=()=>{capture();const [i,j,d]=b.dataset.moveOption.split(',').map(Number);const q=model.perguntas[i],k=j+d;if(k<0||k>=q.opcoes.length)return;[q.opcoes[j],q.opcoes[k]]=[q.opcoes[k],q.opcoes[j]];if(q.correta===j)q.correta=k;else if(q.correta===k)q.correta=j;render();});
      $$('[data-add-option]').forEach(b=>b.onclick=()=>{capture();model.perguntas[Number(b.dataset.addOption)].opcoes.push('');render();});
      $$('[data-add-question]').forEach(b=>b.onclick=()=>{capture();model.perguntas.push({pergunta:'',opcoes:['',''],correta:0});render();});
      $$('[data-remove-question]').forEach(b=>b.onclick=()=>{capture();if(model.perguntas.length===1){ui.toast('A atividade precisa de pelo menos uma pergunta.');return;}model.perguntas.splice(Number(b.dataset.removeQuestion),1);render();});
      for(const[k,key,blank]of[['pair','pares',{termo:'',significado:''}],['word','palavras',{palavra:'',dica:''}]]){
        $('#add-'+k)?.addEventListener('click',()=>{capture();model[key].push({...blank});render();});
        $$('[data-remove-'+k+']').forEach(b=>b.onclick=()=>{capture();if(model[key].length<=2){ui.toast('Mantenha pelo menos dois itens.');return;}model[key].splice(Number(b.dataset[k==='pair'?'removePair':'removeWord']),1);render();});
      }
      window.lucide?.createIcons();
    }
    function chooseType(){
      capture();ui.dialog('Tipo de Atividade',`<label class="mef-field" for="choose-type">Formato<select id="choose-type">${Object.entries(names).map(([k,n])=>option(k,n,k===model.tipo)).join('')}</select></label><div class="mef-actions"><button class="mef-btn" id="type-example">Preencher com exemplo</button><button class="mef-btn primary" id="type-confirm">Confirmar</button></div>`,el=>{
        $('#type-confirm',el).onclick=()=>{model.tipo=$('#choose-type',el).value;el.close();render();};
        $('#type-example',el).onclick=()=>{
          const type=$('#choose-type',el).value,sample=db().tasks.find(t=>t.demonstracao&&t.tipo===type);
          if(!sample){ui.toast('Não há exemplo disponível para este formato.');return;}
          model.tipo=type;
          for(const k of ['perguntas','pares','palavras','trechos'])if(sample[k])model[k]=structuredClone(sample[k]);
          if(type==='leitura'){
            model.perguntasAbertas=sample.perguntas.map((p,i)=>({
              trecho:Math.min(i,sample.trechos.length-1),enunciado:p.pergunta,
              respostaEsperada:p.opcoes[p.correta],criterios:'Mencionar a informação esperada, aceitando paráfrases.'
            }));
            model.perguntas=[];
            model.leituraRevisada=false;
          }
          el.close();
          render();
        };
      });
    }
    typeCard.onclick=chooseType;typeCard.onkeydown=e=>{if(e.key==='Enter'||e.key===' '){e.preventDefault();chooseType();}};
    function cabecalhos(json=false){
      const headers={'Accept':'application/json'};
      if(json)headers['Content-Type']='application/json';
      const csrf=$('meta[name="_csrf"]')?.content;
      const nome=$('meta[name="_csrf_header"]')?.content;
      if(csrf&&nome)headers[nome]=csrf;
      return headers;
    }
    async function requisitar(url,opcoes={}){
      const resposta=await fetch(url,{credentials:'same-origin',...opcoes});
      const dados=await resposta.json().catch(()=>({}));
      if(!resposta.ok)throw new Error(dados.mensagem||dados.detail||`A solicitação falhou (HTTP ${resposta.status}).`);
      return dados;
    }
    async function gravar(status){
      const url=rascunhoId?`${tarefasUrl}/${rascunhoId}`:document.body.dataset.taskSaveUrl;
      if(!url)throw new Error('Endereço de salvamento indisponível.');
      const {id,pdf,pdfAnexado,...dados}=model;
      const salvo=await requisitar(url,{
        method:rascunhoId?'PUT':'POST',headers:cabecalhos(true),body:JSON.stringify({...dados,status})
      });
      tipoPersistido=model.tipo;
      if(!rascunhoId&&status==='Rascunho'){
        rascunhoId=Number(salvo.id);
        if(!rascunhoId)throw new Error('O servidor não identificou o rascunho salvo.');
        history.replaceState(null,'',`${tarefasUrl}/${rascunhoId}/editar`);
      }
    }
    async function anexarPdf(){
      if(!arquivoPdf)return;
      const form=new FormData();
      form.append('arquivo',arquivoPdf);
      await requisitar(`${tarefasUrl}/${rascunhoId}/pdf`,{method:'POST',headers:cabecalhos(),body:form});
      arquivoPdf=null;
      model.pdfAnexado=true;
    }
    function validarTitulo(){
      if(!model.titulo)throw new Error('Preencha o título da tarefa.');
    }
    async function operar(mensagem,acao){
      if(ocupado)return;
      ocupado=true;
      const saveBtn=$('#btn-submit-task'),draftBtn=$('#btn-save-draft');
      saveBtn.disabled=true;draftBtn.disabled=true;content.inert=true;typeCard.inert=true;
      if(model.tipo==='leitura')readingStatus.textContent=mensagem;
      try{
        capture();
        validarTitulo();
        await acao();
      }catch(error){
        alertError(error);
      }finally{
        if(readingStatus.textContent===mensagem)readingStatus.textContent='';
        ocupado=false;saveBtn.disabled=false;draftBtn.disabled=false;content.inert=false;typeCard.inert=false;
      }
    }
    function repartir(texto){
      const trechos=[];
      for(let restante=texto.trim();restante;){
        let corte=Math.min(restante.length,2000);
        if(corte<restante.length){
          const espaco=Math.max(restante.lastIndexOf(' ',corte),restante.lastIndexOf('\n',corte));
          if(espaco>=1000)corte=espaco;
          else if(/[\uD800-\uDBFF]/.test(restante[corte-1]))corte--;
        }
        trechos.push(restante.slice(0,corte).trim());
        restante=restante.slice(corte).trim();
      }
      return trechos;
    }
    function extrairLeitura(){
      return operar('Extraindo texto. Páginas escaneadas podem demorar mais.',async()=>{
        if(!arquivoPdf&&!model.pdfAnexado)throw new Error('Anexe um PDF para extrair o texto.');
        if((model.trechos.some(Boolean)||model.perguntasAbertas.length)
          &&!window.confirm('Substituir os trechos e as perguntas abertas atuais pelo texto extraído?'))return;
        if(!rascunhoId||tipoPersistido!=='leitura')await gravar('Rascunho');
        await anexarPdf();
        const dados=await requisitar(`${tarefasUrl}/${rascunhoId}/leitura/extrair`,{method:'POST',headers:cabecalhos()})
          .catch(error=>{render();throw error;});
        model.trechos=repartir(dados.texto);
        model.perguntasAbertas=[];
        model.leituraRevisada=false;
        render();
        readingStatus.textContent=dados.paginasSemTexto.length
          ?`Confira o PDF. Nenhum texto foi identificado nas páginas ${dados.paginasSemTexto.join(', ')}.`
          :'Texto extraído. Revise os trechos antes de gerar as perguntas.';
      });
    }
    function gerarPerguntas(trecho){
      return operar('Gerando perguntas com Qwen…',async()=>{
        const texto=model.trechos[trecho];
        if(!texto)throw new Error('Preencha e revise o trecho antes de gerar as perguntas.');
        if(model.perguntasAbertas.length>18)throw new Error('Limite de 20 perguntas abertas.');
        if(!rascunhoId||tipoPersistido!=='leitura')await gravar('Rascunho');
        const perguntas=await requisitar(`${tarefasUrl}/${rascunhoId}/leitura/perguntas`,{
          method:'POST',headers:cabecalhos(true),body:JSON.stringify({trecho,texto,quantidade:2})
        });
        model.perguntasAbertas.push(...perguntas);
        model.leituraRevisada=false;
        render();
        readingStatus.textContent='Perguntas geradas. Revise o conteúdo e os critérios antes de publicar.';
      });
    }
    function save(status){
      return operar('Salvando atividade…',async()=>{
        if(window.MefDatas.passada(model.prazo))throw new Error('O prazo não pode estar no passado.');
        if(status==='Ativa'){
          if(!model.alunos.length)throw new Error('Selecione pelo menos um aluno.');
          if(!model.prazo)throw new Error('Informe o prazo.');
          if(model.tipo==='leitura'){
            if(!model.leituraRevisada||!model.perguntasAbertas.length)
              throw new Error('Inclua perguntas abertas e confirme a revisão.');
          }else{
            ui.validateContent(model);
          }
        }
        const midia=$('#mef-task-media')?.files[0];
        if(midia){
          if(midia.size>5*1024*1024)throw new Error('O arquivo deve ter até 5 MB.');
          await gravar('Rascunho');
          const form=new FormData();form.append('arquivo',midia);
          await requisitar(`${tarefasUrl}/${rascunhoId}/midia`,{method:'POST',headers:cabecalhos(),body:form});
        }
        if(model.tipo==='leitura'&&arquivoPdf){
          await gravar('Rascunho');
          await anexarPdf();
          if(status==='Ativa')await gravar(status);
        }else{
          await gravar(status);
        }
        window.location.assign(tarefasUrl);
      });
    }
    $('#btn-save-draft').onclick=()=>save('Rascunho');$('#btn-submit-task').onclick=()=>save('Ativa');
    render();
    const loadUrl=document.body.dataset.taskLoadUrl;
    if(loadUrl){
      $('#btn-save-draft').disabled=true;
      $('#btn-submit-task').disabled=true;
      (async()=>{
        try{
          const res=await fetch(loadUrl,{credentials:'same-origin',headers:{'Accept':'application/json'}});
          if(!res.ok)throw new Error(`Rascunho indisponível (HTTP ${res.status}).`);
          const data=await res.json();
          tipoPersistido=data.tipo;
          model={...model,...data,perguntas:data.perguntas?.length?data.perguntas:[{pergunta:'',opcoes:['',''],correta:0}],
            pares:data.pares?.length?data.pares:[{termo:'',significado:''},{termo:'',significado:''}],
            palavras:data.palavras?.length?data.palavras:[{palavra:'',dica:''},{palavra:'',dica:''}],
            trechos:data.trechos?.length?data.trechos:[''],perguntasAbertas:data.perguntasAbertas||[]};
          $('#task-title').value=model.titulo||'';
          $('#task-instructions').value=model.instrucoes||'';
          $('#task-deadline').value=model.prazo||'';
          const selected=new Set((model.alunos||[]).map(String));
          $$('.chk-student').forEach(input=>input.checked=selected.has(input.value));
          $('.page-title').textContent='Editar Rascunho';
          $('#btn-submit-task').textContent='Publicar Atividade';
          render();
          $('#btn-save-draft').disabled=false;
          $('#btn-submit-task').disabled=false;
          const del=$('#mef-delete-task');
          if(del){del.hidden=false;del.onclick=async()=>{
            if(ocupado)return;
            if(!await window.MEFConfirm('Excluir atividade?', 'Este rascunho será excluído permanentemente.'))return;
            if(ocupado)return;
            ocupado=true;del.disabled=true;$('#btn-save-draft').disabled=true;$('#btn-submit-task').disabled=true;
            try{await requisitar(`${tarefasUrl}/${rascunhoId}`,{method:'DELETE',headers:cabecalhos()});location.assign(tarefasUrl);}
            catch(e){alertError(e);ocupado=false;del.disabled=false;$('#btn-save-draft').disabled=false;$('#btn-submit-task').disabled=false;}
          };}

        }catch(e){alertError(e);$('#btn-save-draft').disabled=true;$('#btn-submit-task').disabled=true;}
      })();
    }
  }
  try{common();editor();}catch(error){alertError(error);}
})();
