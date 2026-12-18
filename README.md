# TridentPlus

适用于 **Paper 1.20.1** 的强化三叉戟插件。物品本身仍然是原版三叉戟，因此可以像原版一样在附魔台/铁砧上附魔、用铁砧修复，也支持原版耐久和附魔光效。

## 合成

```
海洋之心   钻石   海洋之心
钻石       三叉戟  钻石
潮涌核心   钻石   潮涌核心
```

- 上排两个角：`HEART_OF_THE_SEA`（海洋之心/海洋核心）
- 下排两个角：`CONDUIT`（潮涌核心）
- 上中、左中、右中、下中：`DIAMOND`（钻石）
- 中间：任意 `TRIDENT`（三叉戟）

合成结果是带有自定义名称、 lore 和持久化标记的强化三叉戟。

![正确配方](recipe-guide.png)

## 使用

### 切换投掷模式

手持强化三叉戟，**潜行 + 右键** 在两种模式之间切换：

- **普通**：保持原版逻辑。有忠诚附魔时，三叉戟命中后飞回玩家；没有忠诚时按原版插在地上/可拾取。
- **环绕**：需要**忠诚**附魔。三叉戟命中或落地后自动飞回玩家，但不会直接进入背包，而是在玩家周围环绕攻击。

切换时会在动作栏显示当前模式；未附魔忠诚时选择环绕会提示“需要忠诚”。

### 环绕模式

1. 投出强化三叉戟。
2. 命中实体/方块，或飞行超时后，开始自定义忠诚返回。
3. 返回玩家身边后进入环绕：三叉戟以玩家为中心旋转。
4. 对周围除投掷者以外的实体造成伤害，默认**最多 10 次有效伤害**；每次冷却只命中一个目标，优先选择离环绕三叉戟最近的实体。
5. 达到 10 次、超时或玩家退出/换世界后，三叉戟回到背包；玩家死亡时掉落在死亡位置；背包满时掉落在脚边。

默认只伤害非玩家生物；可在配置中打开 `orbit.affect-other-players` 来允许命中其他玩家（投掷者始终免疫）。盔甲架默认也被忽略，可把 `orbit.ignore-armor-stands` 改为 `false`。

### 强化属性

- 投掷伤害：默认 ×1.5（原版 8 → 12）
- 初速/射程：默认 ×1.35
- 近战攻击伤害：默认 +2（主手，原版 9 → 11）
- 环绕单次伤害：默认 8.0，可通过配置调整

所有数值都在 `config.yml` 中。

## 命令与权限

| 命令 | 说明 | 权限 |
| --- | --- | --- |
| `/tridentplus give [玩家]` | 获取一把强化三叉戟 | `tridentplus.admin` |
| `/tridentplus reload` | 重载配置与配方 | `tridentplus.admin` |

别名：`/tplus`、`/etrident`。默认仅 OP 可用。

## 配置要点

```yaml
enhanced:
  damage-multiplier: 1.5
  velocity-multiplier: 1.35
  melee-damage-bonus: 2.0

orbit:
  max-hits: 10
  damage-per-hit: 8.0
  hit-cooldown-ticks: 8
  max-duration-ticks: 200
  radius: 2.35
  height: 1.15
  angular-speed: 0.28
  hit-radius: 4.0
  hit-height: 3.0
  affect-other-players: false
  ignore-armor-stands: true
  reset-invulnerability: true
  knockback: 0.25

return:
  speed: 1.15
  max-flight-ticks: 100
```

- `hit-radius` / `hit-height`：以玩家为中心检测伤害的范围。
- `max-duration-ticks`：环绕最长时间，避免没有目标时无限环绕。
- `reset-invulnerability`：命中前清除目标的受伤无敌帧，保证 10 次伤害能稳定打满。

## 构建

项目使用 Maven，目标 Java 17：

```powershell
$env:JAVA_HOME = 'C:\Program Files\Java\jdk-17'
$env:Path = "$env:JAVA_HOME\bin;$env:Path"
mvn clean package
```

产物：`target/TridentPlus-1.0.4.jar`

安装：把 jar 放进 Paper 1.20.1 服务器的 `plugins/` 目录，重启服务器。首次启动会生成 `plugins/TridentPlus/config.yml`。

## 说明

该插件没有使用 NMS，只依赖 Paper API。所有抛射物与环绕展示均为 Bukkit 实体，因此不需要客户端模组或资源包。

## 版本

- **1.0.4**：按“两种核心”版本修改配方——上排两角海洋之心、下排两角潮涌核心，四条边中间钻石，中心三叉戟。
- **1.0.3**：修正物品译名（`CONDUIT` = 潮涌核心，`HEART_OF_THE_SEA` = 海洋之心）；支持多种四角材质组合。
- **1.0.2**：环绕伤害改为每次冷却只命中一个目标并优先攻击离三叉戟最近的实体，避免 10 次伤害被一群动物瞬间消耗；伤害检测范围至少覆盖环绕半径；增加配方结果的 `PrepareItemCraftEvent` 兜底。
- **1.0.1**：修复 Paper 1.20.1 上创建强化三叉戟时 `CraftMetaItem#getAttributeModifiers` 的空指针异常。
- 1.0.0：首个版本。

