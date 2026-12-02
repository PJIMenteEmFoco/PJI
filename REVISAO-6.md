# Revisão 6
Base: revisão 5. Correções verificadas por inspeção estática:
- Calendários compactos de professor e aluno usam marcação idêntica, CSS extraído do professor e um único script de calendário; mês/ano atuais e destaque de hoje. O adaptador de selects não interfere nesses menus.
- Mensagens vazias geradas pela lista de tarefas recebem a classe tipográfica comum; estados original-empty também incluídos.
- Removidos três SVGs decorativos de livro, links de demonstração nas tarefas do aluno e referência a script inexistente; rota do menu corrigida.
- Dependência Thymeleaf duplicada removida do pom.xml.
- 45 scripts externos passaram em node --check. Marcação dos calendários comparada por igualdade textual. Não foi possível baixar Maven 3.9.16; compilação Java, navegador, banco e SMTP não foram validados. Não constitui auditoria completa linha a linha dos 129 arquivos Java. Nenhuma alteração Java ou de banco nesta revisão.
- SMTP ainda depende do diagnóstico do servidor real e credenciais; links localhost só funcionam na máquina do servidor. Não há confirmação de entrega de e-mail.
