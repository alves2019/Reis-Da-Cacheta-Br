# Backend online — Reis da Cacheta

## O que está implementado no repositório
- Modelo de salas, participantes, assentos, eventos e sessão privada.
- RLS para impedir que o aplicativo leia o baralho ou as mãos de outros jogadores.
- RPCs autenticadas para criar sala e entrar por código.
- Edge Function `cacheta-api` que valida o token do usuário.
- Início de partida no servidor: gera e embaralha 108 cartas, distribui 9 por participante, define vira, monte e placar inicial.
- Consulta privada de estado: cada usuário recebe apenas a própria mão.
- Ações transacionais de turno: comprar do monte, comprar do descarte e descartar; valida jogador da vez e carta pertencente à mão.
- Batida atravessada validada no servidor; tentativa incorreta registra três rodadas de penalidade sem impedir o jogador de continuar na partida.
- Bloqueio transacional de compra do descarte durante a penalidade e decremento do contador ao iniciar cada rodada seguinte.
- Ao esvaziar o monte, o servidor embaralha novamente o descarte, mantendo a carta do topo na mesa.
- A passagem de turno procura o próximo assento efetivamente ocupado, sem pressupor assentos contíguos.
- Camada Android `CachetaOnline`: cadastro/login Supabase Auth e chamadas autenticadas para criar/entrar em sala, marcar pronto, iniciar partida, consultar mão privada e executar ações.
- Eventos públicos de lobby/turno sem expor cartas ocultas.

## Publicação (ainda não realizada)
1. Criar projeto Supabase.
2. Executar todo o arquivo `backend/supabase/schema.sql` no SQL Editor.
3. Instalar Supabase CLI, autenticar e vincular o projeto.
4. Executar `supabase functions deploy cacheta-api --no-verify-jwt`.
5. Configurar secrets da Edge Function: `SUPABASE_URL`, `SUPABASE_ANON_KEY`, `SUPABASE_SERVICE_ROLE_KEY`.
6. Configurar um provedor de autenticação e testar com duas ou mais contas.
7. Compilar o Android informando apenas URL e chave pública anon: `gradle assembleDebug -PSUPABASE_URL=https://SEU-PROJETO.supabase.co -PSUPABASE_ANON_KEY=SUA_CHAVE_ANON`.
8. A camada Android usa `BuildConfig.SUPABASE_URL` e `BuildConfig.SUPABASE_ANON_KEY`. O app não deve receber `SUPABASE_SERVICE_ROLE_KEY`.
9. Não colocar a chave service_role no Android, no repositório ou em arquivos distribuídos.

## API
POST para `/functions/v1/cacheta-api` com `Authorization: Bearer <access_token>` e JSON:
- `{"action":"create_room","title":"Mesa dos Reis","targetPoints":5}`
- `{"action":"join_room","code":"ABC123"}`
- `{"action":"ready","roomId":"UUID","ready":true}`
- `{"action":"start_game","roomId":"UUID"}` — somente dono, pelo menos 2 jogadores e demais participantes prontos.
- `{"action":"my_state","roomId":"UUID"}` — estado público + somente a mão do usuário.
- `{"action":"game_action","roomId":"UUID","gameAction":"draw_stock"}`
- `{"action":"game_action","roomId":"UUID","gameAction":"draw_discard"}`
- `{"action":"game_action","roomId":"UUID","gameAction":"discard","cardId":12}`

## Limitações que ainda impedem lançamento
O backend está em fase de fundação e não foi executado em um projeto Supabase real. A camada Android de autenticação e chamadas foi preparada, mas ainda precisa ser conectada a URL/chave anon de um projeto real e integrada à interface de salas/mesa. Ainda faltam validação de combinações/batida, pontuação e eliminação no servidor, regras completas da variante, reconexão, abandono/timeout, chat/convites, rate limiting e testes SQL/concorrência. Não apresentar como versão pronta para lançamento.

Nenhum serviço externo foi criado, ativado ou pago por este trabalho.
