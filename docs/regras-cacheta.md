# Regras do Reis da Cacheta — versão inicial

Este documento registra regras públicas da modalidade Cacheta tradicional para implementar um motor de jogo independente. Não reproduz código, telas, textos de interface, ativos ou infraestrutura de terceiros.

## Mesa tradicional
- De 2 a 5 participantes.
- Partidas configuradas para 5 ou 7 pontos.
- Cada participante recebe 9 cartas.
- Objetivo: formar jogos válidos e bater antes dos adversários.
- Combinações: trincas de mesmo valor e sequências de pelo menos três cartas consecutivas do mesmo naipe.
- A vira define o coringa: próxima carta de maior valor do mesmo naipe.
- O coringa substitui uma carta necessária em uma combinação válida.

## Pontuação da rodada
- Quem bate mantém sua pontuação.
- Batida com 9 cartas: os demais participantes ativos perdem 1 ponto.
- Batida com 10 cartas: os demais participantes ativos perdem 2 pontos.
- Participante com zero pontos é eliminado.
- Vence quem permanecer por último com pontos.

## Prioridade em batidas simultâneas
- A prioridade segue a ordem de proximidade em relação a quem descartou.
- Se houver batidas com 9 e 10 cartas, prevalece a batida com 10.
- Se dois participantes baterem com a mesma quantidade de cartas, nenhum deles perde pontos nessa resolução.

## Reentrada e entrada tardia
A implementação deve tratar essas opções como configurações de mesa e validar a elegibilidade no servidor:
- Reentrada: no momento da eliminação, mediante pagamento da inscrição aplicável, retornando com a pontuação do participante ativo com menor pontuação; indisponível quando resta apenas um participante ativo.
- Entrada tardia: regra de janela configurável; referência inicial: até a 2ª rodada em partidas de 7 pontos e até a 1ª rodada em partidas de 5 pontos.

## Ações especiais
- Em mesa com coringa, o primeiro participante a agir pode ter a opção de comprar a vira disponível no descarte, conforme configuração.
- A variante sem coringa e a opção de comprar duas vezes ficam fora do primeiro lançamento e poderão ser adicionadas como variante separada.

## Requisitos de implementação
- O servidor é a autoridade sobre baralho, embaralhamento, distribuição, turno, compras, descartes, batidas, pontuação e eliminações.
- O cliente nunca decide o resultado de uma jogada; envia uma intenção e recebe o estado validado pelo servidor.
- Usar gerador aleatório seguro no servidor e registrar eventos suficientes para auditoria e reconciliação.
- Testes automatizados devem cobrir combinações válidas/inválidas, uso de coringa, batidas simultâneas, ordem de prioridade, pontuação e eliminação.

## Observação
Esta é uma especificação inicial baseada em regras públicas da Cacheta tradicional. Antes de lançar, os detalhes devem ser confirmados em testes de mesa e revisados para resolver variações regionais e regras específicas escolhidas pelo produto.
