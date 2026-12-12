# Backend online — Reis da Cacheta

## Estado
Este repositório agora contém a primeira migração SQL do backend Supabase: perfis, salas, assentos, sessão privada, eventos públicos, RLS e RPCs para criar/entrar em salas.

**Isto ainda não é um servidor publicado.** Não existe projeto Supabase conectado, URL/chave de ambiente, autenticação configurada nem Edge Function de partidas implantada. O APK não deve tentar conectar até esses itens existirem.

## Segurança e desenho
- Android usa somente a chave pública/anon e sessão autenticada; nunca colocar `service_role` no APK.
- `game_sessions.state` guarda o estado privado (baralho, mãos e turno) e não tem política de leitura/escrita para clientes.
- O cliente não pode alterar assentos, placar, baralho ou eventos diretamente.
- Uma Edge Function/server autoritativo deve validar usuário, sala, revisão/turno, compra, descarte, coringa, batida e pontuação em transação; depois atualiza `game_sessions` e grava somente o payload público em `game_events`.
- Realtime deve transmitir lobby e eventos públicos, nunca mãos ou baralho ocultos.
- O RPC `create_cacheta_room` cria sala e coloca o dono no assento 0. `join_cacheta_room` aceita código e reserva o primeiro assento livre (até 5 jogadores).

## Ativação necessária
1. Criar um projeto Supabase e aplicar `backend/supabase/schema.sql` no SQL Editor.
2. Configurar Auth (e-mail ou provedor escolhido), URL e chave pública no app via variáveis de build.
3. Implantar Edge Functions para iniciar partida e executar ações validadas; adicionar testes concorrentes e de reconexão.
4. Configurar segredos no ambiente de deploy. Não inserir segredos no GitHub nem no APK.
5. Validar RLS com duas contas reais antes de abrir o multiplayer.

## Custos
Nenhum serviço externo foi contratado ou ativado por esta alteração. Verificar limites e preços do plano escolhido antes de disponibilizar o servidor.
