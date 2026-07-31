# AutoHome

![AutoHome Banner](assets/banner.svg)

Mod client-side para Minecraft Fabric 1.21.10 que detecta movimentos bruscos de teleporte e envia automaticamente o comando `/home <nome>`.

<p align="center">
  <img src="assets/icon.svg" alt="AutoHome icon" width="140" />
</p>

**Autor:** Mirosmar Oliveira  
**Site:** https://mirosmaroliveira.github.io/me/

## O que é

O AutoHome foi criado para ajudar jogadores que usam um comando de home em servidores que permitem esse tipo de automação. O mod monitora o movimento do jogador e, quando identifica uma mudança repentina de posição maior que o limite configurado, executa o comando `/home` com o nome definido pelo usuário.

## Como funciona

- O mod fica ouvindo o jogador enquanto ele anda ou teleporta.
- Ele calcula a distância entre a posição atual e a última posição registrada.
- Se a diferença ultrapassar o limite configurado, ele envia imediatamente `/home <home>`.
- A lógica é simples: o mod não inventa teleporte; ele apenas detecta uma mudança grande de posição e repete o comando de home.

## Comandos

| Comando | Função |
| --- | --- |
| `F6` | Ativa ou desativa o mod. |
| `F7` | Ativa ou desativa o retorno automático (reconnect). |
| `/autohome status` | Alterna o estado do AutoHome e mostra o status atual. |
| `/autohome` | Exibe o menu de uso do comando. |
| `/autohome home <nome>` | Define o nome da home a ser usada. Exemplo: `/autohome home casa`. |
| `/autohome distance <blocos>` | Define o limite de teleporte em blocos. Exemplo: `/autohome distance 20`. |
| `/autohome reconnect` | Ativa ou desativa o retorno automático para o servidor. |
| `/autohome reconnect <comando>` | Define o comando que será executado ao chegar no lobby. Exemplo: `/autohome reconnect /server sharkcraft`. |
| `/autohome lobby` | Mostra as coordenadas atuais do lobby e a tolerância. |
| `/autohome lobby set <x> <y> <z>` | Define novas coordenadas do lobby. Exemplo: `/autohome lobby set -41 48 0`. |
| `/autohome lobby tolerance <raio>` | Define a distância máxima de tolerância para reconhecer o lobby. |
| `/autohome lobby reset` | Restaura os valores padrão do lobby (x=-41, y=48, z=0, tolerância=4). |
| `/autohome hud toggle` | Mostra ou esconde o HUD na tela. |
| `/autohome hud show` | Mantém o HUD visível. |
| `/autohome hud hide` | Esconde o HUD. |
| `/autohome hud x <valor>` | Ajusta a posição horizontal do HUD. |
| `/autohome hud y <valor>` | Ajusta a posição vertical do HUD. |
| `/autohome hud scale <valor>` | Ajusta o tamanho do HUD. Valor entre 0.5 e 3.0. |
| `/autohome hud opacity <valor>` | Ajusta a transparência do HUD. Valor entre 0.1 e 1.0. |
| `/autohome hud reset` | Restaura a posição padrão, escala e opacidade do HUD. |

### Como usar os comandos de HUD

- `/autohome hud scale 1.5` → aumenta o tamanho do HUD para 150%.
- `/autohome hud opacity 0.5` → deixa o HUD meio transparente.
- `/autohome hud opacity 0.3` → deixa o HUD bem transparente.
- `/autohome hud opacity 1.0` → deixa o HUD totalmente opaco.
- `/autohome hud show` → mantém o HUD visível.
- `/autohome hud hide` → esconde o HUD.

### Exemplos

```text
/autohome
/autohome status
/autohome home casa
/autohome distance 20
/autohome reconnect
/autohome reconnect /server sharkcraft
/autohome lobby
/autohome lobby set -41 48 0
/autohome lobby tolerance 4
/autohome lobby reset
/autohome hud toggle
/autohome hud show
/autohome hud hide
/autohome hud x 50
/autohome hud y 40
/autohome hud scale 1.5
/autohome hud opacity 0.5
/autohome hud reset
```

## Teclas configuráveis

As teclas padrão aparecem em:

- Opções → Controles → Teclas

Teclas padrão:

- `F6` para ativar/desativar o mod.
- `H` para mostrar/esconder o HUD.
- `F7` para ativar/desativar o retorno automático (reconnect).

Você pode trocar qualquer uma dessas teclas na interface de controles do jogo.

## Configuração

As configurações são salvas em:

- `.minecraft/config/autohome.json`

Exemplo de arquivo:

```json
{
  "enabled": true,
  "teleportDistance": 20.0,
  "homeName": "casa",
  "hudEnabled": true,
  "hudVisible": true,
  "hudX": 790,
  "hudY": 35,
  "hudScale": 1.0,
  "hudOpacity": 0.3,
  "reconnectEnabled": true,
  "reconnectCommand": "/server sharkcraft",
  "lobbyX": -41.0,
  "lobbyY": 48.0,
  "lobbyZ": 0.0,
  "lobbyTolerance": 4.0
}
```

## Instalação

1. Baixe o arquivo `.jar` gerado na pasta `build/libs`.
2. Coloque o arquivo na pasta `mods` do seu cliente Fabric.
3. Inicie o Minecraft com o Fabric Loader.

### Download direto

Você também pode baixar o JAR pronto diretamente da página de releases:

`https://github.com/MirosmarOliveira/AutoHomeClient/releases/download/v1.0.0/autohome-1.0.0.jar`

## Compilar no Windows 11

Requer **Java 21**.

```powershell
./gradlew.bat build
```

O JAR será gerado em:

`build/libs/autohome-1.0.0.jar`

## Observações importantes

- Este mod é **client-side**.
- Ele não concede permissões no servidor.
- Ele apenas envia `/home <nome>` como o próprio jogador.
- Use somente em servidores onde esse tipo de automação seja permitida.

## Licença

Este projeto está licenciado sob a licença MIT.

