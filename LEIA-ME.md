# 🚦 RotaLucro Android — Semáforo de Corridas (Uber • 99 • inDrive)

Este app **abre o RotaLucro** (https://rotalucro-rotapro1.vercel.app/) por dentro e **liga ele ao semáforo**:

- 🔗 **Metas e custos vêm do RotaLucro.** O que você preenche na aba *Cálculo* (meta por km, meta por hora,
  valor mínimo, nota mínima, combustível, consumo, manutenção, seguro+IPVA, km/mês) vai sozinho para o semáforo.
  O custo por km é calculado igual: combustível ÷ consumo + (manutenção + seguro/IPVA) ÷ km por mês.
- 📲 **Corrida lida vai para o Semáforo do RotaLucro.** Quando toca corrida, o app preenche
  *Valor*, *Distância*, *Tempo*, *Deslocamento até o passageiro* e *Nota* no Semáforo do site.
- 🟢 **Botão flutuante** por cima da Uber/99/inDrive, com botão *RotaLucro* para voltar ao app.
- 💾 Seus dados do RotaLucro (corridas, ranking) continuam salvos no celular normalmente.


Quando toca uma corrida, o app lê a tela, calcula e mostra no **botão flutuante**:

- **R$ por km** = valor ÷ (km até o passageiro + km da viagem)
- **R$ por hora** = valor ÷ tempo total (busca + viagem)
- **Nota do passageiro**
- **Lucro** = valor − (km total × seu custo por km)

E fala em voz alta: *"Aceitar. 2 e 50 por quilômetro, 62 e 50 por hora, lucro de 24 e 60 reais."*

| Cor | Significa |
|---|---|
| 🟢 ACEITAR | passou em todas as suas metas |
| 🟡 ANALISAR | falhou em 1 meta |
| 🔴 RECUSAR | falhou em 2 ou mais metas, ou dá prejuízo |

## Como gerar o APK

**Opção A — Android Studio:** File > Open > pasta `SemaforoCorridas` > aguarde o Gradle > Build > Build APK(s).

**Opção B — sem computador potente (GitHub):** suba a pasta num repositório do GitHub.
A aba **Actions** gera o APK sozinha; baixe em *Artifacts > RotaLucro-apk*.

## Como ativar no celular

1. Instale o APK e abra o app.
2. Toque na faixa vermelha **"Semáforo desligado"** > **"1. Ativar leitura de tela"** > Apps instalados > **RotaLucro** > ativar.
   - Se aparecer *"Configuração restrita"* (Android 13+): Configurações > Apps > RotaLucro >
     ⋮ > **Permitir configurações restritas**, e ative de novo.
3. Volte ao app e preencha a aba **Cálculo** do RotaLucro (metas e custos). Pronto, já sincroniza.
4. Na tela de ajustes, toque em **"Simular corrida boa"** para ver o botão flutuante funcionando.
5. Abra a Uber/99/inDrive e fique online. O botão muda de cor sozinho quando toca corrida.

Botão flutuante: **arraste** para mover, **toque** para abrir/fechar os detalhes.

## Para quem mexe no código do site (opcional)

Dentro do app Android, o site ganha:

```js
window.RotaLucroApp?.nativo            // true quando aberto pelo app Android
window.RotaLucroNativo.status()        // JSON: { acessibilidadeAtiva, versao, ultimaCorrida }
window.RotaLucroNativo.abrirAcessibilidade()
window.RotaLucroNativo.abrirAjustes()
window.RotaLucroNativo.salvarConfig(JSON.stringify({ custoKm, metaKm, metaHora, minValor, minNota, falar }))

// Cada corrida lida na Uber/99/inDrive:
window.addEventListener('rotalucro:corrida', e => {
  const c = e.detail; // { app, valor, km, kmBusca, kmViagem, minutos, nota, porKm, porHora, custo, lucro, sinal, motivos, quando }
});
```

Hoje a ligação é feita pelos **nomes dos campos** que aparecem na tela (ex.: "Meta de ganho por km (R$)").
Se renomear esses campos no site, ajuste as chaves em `app/src/main/assets/ponte.js`.

## Ajustes no código

- Endereço do site: `MainActivity.SITE`
- Pacotes lidos: `RideParser.APPS` e `res/xml/accessibility_config.xml`
- Regras do semáforo: `RideEvaluator.evaluate`
- Velocidade usada quando o app não mostra o tempo: `VELOCIDADE_MEDIA` (25 km/h)

## Limitações

- Se a Uber/99/inDrive mudar o layout da tela de oferta, pode ser preciso ajustar os padrões em `RideParser.kt`.
- Algumas versões dos apps desenham a oferta como imagem (sem texto acessível); nesse caso o semáforo não consegue ler.
- O app só mostra a recomendação; ele **não** aceita nem recusa corridas sozinho.
