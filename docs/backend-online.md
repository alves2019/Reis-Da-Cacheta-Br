# Backend online — Reis da Cacheta

## O que está implementado no repositório
- Modelo de salas, participantes, assentos, eventos e sessão privada.
- RLS para impedir que o aplicativo leia o baralho ou as mãos de outros jogadores.
- RPCs autenticadas para criar sala e entrar por código.
- Edge Function `cacheta-api` que valida o token do usuário.
- Início de partida no servidor: gera e embaralha 108 cartas, distribui 9 por participante, define vira, monte e placar inicial.
- Consulta privada de estado: cada usuário recebe apenas a própria mão.
- Ações transacionais de turno: comprar do monte, comprar do descarte e descartar; valida jogador da vez e carta pertencente à mão.
- Eventos públicos de lobby/turno sem expor cartas ocultas.

## Publicação (ainda não realizada)
1. Criar projeto Supabase.
2. Executar todo o arquivo `backend/supabase/schema.sql` no SQL Editor.
3. Instalar Supabase CLI, autenticar e vincular o projeto.
4. Executar `supabase functions deploy cacheta-api --no-verify-jwt`.
5. Configurar secrets da Edge Function: `SUPABASE_URL`, `SUPABASE_ANON_KEY`, `SUPABASE_SERVICE_ROLE_KEY`.
6. Configurar um provedor de autenticação e testar com duas ou mais contas.
7. Não colocar a chave service_role no Android, no repositório ou em arquivos distribuídos.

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
O backend está em fase de fundação e não foi executado em um projeto Supabase real. Ainda faltam validação de combinações/batida, pontuação e eliminação no servidor, reembaralhamento do descarte quando o monte acaba, ordem inicial/virada e regras de prioridade da variante, reconexão, abandono/timeout, chat/convites, rate limiting, testes SQL/concorrência e integração do Android com URL/projeto e autenticação reais. O descarte atual avança o turno de forma circular e não encerra a rodada por batida. Não apresentar como versão pronta para lançamento.

Nenhum serviço externo foi criado, ativado ou pago por este trabalho.
