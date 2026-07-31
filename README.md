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
| `/autohome status` | Alterna o estado do AutoHome e mostra o status atual. |
| `/autohome` | Exibe o menu de uso do comando. |
| `/autohome home <nome>` | Define o nome da home a ser usada. Exemplo: `/autohome home casa`. |
| `/autohome distance <blocos>` | Define o limite de teleporte em blocos. Exemplo: `/autohome distance 20`. |
| `/autohome hud toggle` | Mostra ou esconde o HUD na tela. |
| `/autohome hud show` | Mantém o HUD visível. |
| `/autohome hud hide` | Esconde o HUD. |
| `/autohome hud x <valor>` | Ajusta a posição horizontal do HUD. |
| `/autohome hud y <valor>` | Ajusta a posição vertical do HUD. |
| `/autohome hud reset` | Restaura a posição padrão do HUD. |

### Exemplos

```text
/status
/autohome casa
/autohome distance 20
/autohome status
```

## Tecla configurável

A tecla `F6` aparece em:

- Opções → Controles → Teclas

Você pode trocar a tecla a qualquer momento pela interface do jogo.

## Configuração

As configurações são salvas em:

- `.minecraft/config/autohome.json`

Exemplo de arquivo:

```json
{
  "enabled": true,
  "teleportDistance": 20.0,
  "homeName": "casa"
}
```

## Instalação

1. Baixe o arquivo `.jar` gerado na pasta `build/libs`.
2. Coloque o arquivo na pasta `mods` do seu cliente Fabric.
3. Inicie o Minecraft com o Fabric Loader.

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

