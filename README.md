# RunesReforged Agent（可选加固组件 / Optional hardening agent）

> **Source-available, view-only.** The source is published so you can audit it. You may not copy, reuse, adapt or redistribute it. See [LICENSE.txt](LICENSE.txt).
> **仅供查阅。** 源码公开是为了让你审查它，不允许复制、套用、改编或转载。详见 [LICENSE.txt](LICENSE.txt)。

## What it is / 它是什么

An **optional** companion to the RunesReforged mod. It adds an extra layer around the mod's player-protection logic (absolute invulnerability and death-save) so that it still holds up next to mods that apply forceful kill or removal effects. The mod works without it; the mod's own Mixin-based protection is always active.

RunesReforged 模组的**可选**配套组件，为模组的玩家保护逻辑（绝对无敌、保命）多加一层防线，使其在与带有强力秒杀、直接移除实体效果的模组共存时依然可靠。没有它模组也能正常运行，模组自带的 Mixin 保护始终生效。

## What it does / 它做了什么

When the game defines these classes it inserts a short check at the start of a few methods. The check is skipped unless RunesReforged is running and has confirmed that this agent's API version matches.

游戏加载下列类时，在少数方法开头插入一小段判断；只有 RunesReforged 在运行并确认本 Agent 的 API 版本一致后，判断才会生效。

| Class / 类 | Methods / 方法 | Purpose / 用途 |
| --- | --- | --- |
| `LivingEntity` | `hurt`, `die`, `setHealth`, `getHealth`, `isDeadOrDying` | Ignore damage, death and health drops for a player that is invulnerable by the mod / 对被模组判定为无敌的玩家，忽略伤害、死亡与血量下降 |
| `Entity` | `setRemoved`, writes to `removalReason` | Refuse KILLED / DISCARDED removal of such a player / 拒绝对此类玩家的 KILLED / DISCARDED 移除 |
| `SynchedEntityData` | `set` | Refuse negative health values written to such a player / 拒绝向此类玩家写入负血量 |

It does **not** open network connections, write files, read your account or session data, or touch anything outside these three classes. The only things it reads are game class files (to compute bytecode frames), and its only output is a few lines on stderr.
它**不会**联网、写文件、读取账号或会话数据，也不会改动这三个类之外的任何东西；它读取的只有游戏的 class 文件（用于计算字节码栈帧），唯一的输出是 stderr 上的几行日志。

## How to enable / 如何启用

The agent is loaded by the JVM only because **you** add a launch argument. Nothing inside the mod jar attaches or loads it.
Agent 只会因为**你**添加启动参数而被 JVM 加载，模组 jar 内不包含也不会自行加载它。

1. Download `RunesReforged-Agent-<version>.jar`. **The version must match the mod version.** **Do not put it in the `mods` folder** — it is a JVM agent, not a Forge mod, and the game will not load it from there. Keep it somewhere else, ideally a path with only ASCII characters. / 下载与模组版本一致的 Agent jar。**不要放进 `mods` 文件夹**：它是 JVM Agent 而不是 Forge 模组，放在那里不会被加载。请放到别处，路径最好只含英文字符。
2. Add this JVM argument (use the real path) / 添加 JVM 参数（路径改成真实位置）：

   ```
   -javaagent:C:/path/to/RunesReforged-Agent-1.0.0-1.20.1.jar
   ```

   - Client: the "JVM arguments" field of your launcher. / 客户端：启动器的“JVM 参数”。
   - Forge server: add the line to `user_jvm_args.txt`. / Forge 服务端：写入 `user_jvm_args.txt`。

3. Optional switches, appended after `=` / 可选开关，写在 `=` 之后：

   ```
   -javaagent:RunesReforged-Agent-1.0.0-1.20.1.jar=syncherGuard=true,removalGuard=true
   ```

## How to check / 如何确认生效

- **`latest.log`** contains `[QuqiAgent] external hardening agent detected and activated`. This line is the reliable confirmation. / `latest.log` 中出现该行才是可靠的生效标志。
- The agent itself prints `[QuqiAgent] loaded (api=1, ...)` to stderr very early, before the game's logging starts, so it shows in the launcher's console / output window but **not** in `latest.log`. / Agent 自己的 `loaded` 行在游戏日志启动之前输出到 stderr，只会出现在启动器的控制台/输出窗口，**不会**写进 `latest.log`。
- If `latest.log` says the API does not match, use the agent jar that matches your mod version. / 若提示 API 不匹配，请换成与模组版本一致的 Agent。
- If neither line appears, the `-javaagent` argument was not applied. / 两行都没有，说明 `-javaagent` 参数没有生效。

## How to remove / 如何移除

Delete the `-javaagent` argument. **Do this before removing RunesReforged from the game**, the agent is meant to be used together with the mod. / 删除 `-javaagent` 参数即可。**移除 RunesReforged 之前请先删掉它。**

## Build (for auditing) / 构建（用于核对）

```
./gradlew agentJar agentSourceZip
```

Output goes to `build/agent-dist/`. The jar contains `META-INF/LICENSE.txt` and `META-INF/THIRD_PARTY_NOTICES.txt` (ASM, BSD-3-Clause).
