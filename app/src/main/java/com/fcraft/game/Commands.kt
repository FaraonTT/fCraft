package com.fcraft.game

import com.fcraft.core.ItemStack
import com.fcraft.core.Reg

/**
 * Выполняет команду из диалога «⌘». В отличие от первой версии:
 *  - работает под lock (игровой поток не гоняется с UI),
 *  - /kill не перебивается закрытием диалога,
 *  - /tp сбрасывает скорость и падение, не ставит игрока внутрь земли,
 *  - сообщение очищает интерфейс (по таймеру).
 */
fun GameSession.runCommand(raw: String) {
    synchronized(lock) {
        val parts = raw.trim().removePrefix("/").split(Regex("\\s+")).filter { it.isNotBlank() }
        var result = ""
        if (parts.isNotEmpty()) {
            result = try {
                execCommand(parts)
            } catch (e: Exception) {
                e.message ?: "Ошибка команды"
            }
        }
        if (result.isNotEmpty()) message = result
        refreshHud()
        if (overlay == Overlay.COMMAND) overlay = Overlay.NONE
    }
}

private fun GameSession.execCommand(p: List<String>): String = when (p[0].lowercase()) {
    "help" -> "/give <предмет> [число] · /tp x y z · /heal · /time day|night · /fly · /kill"
    "heal" -> {
        player.health = 20f
        player.hunger = 20f
        "Здоровье и голод восстановлены"
    }
    "kill" -> {
        if (creative) {
            "В творческом режиме команда не действует"
        } else {
            player.health = 0f
            overlay = Overlay.DEAD
            input.reset()
            "Команда выполнена"
        }
    }
    "fly" -> {
        if (!creative) {
            "Полёт доступен только в творческом режиме"
        } else {
            player.flying = !player.flying
            flyHud = player.flying
            if (player.flying) "Полёт включён" else "Полёт выключен"
        }
    }
    "time" -> {
        val arg = p.getOrNull(1)?.lowercase()
        dayTime = when (arg) {
            "night" -> 850f
            "noon" -> 300f
            else -> arg?.toFloatOrNull()?.coerceIn(0f, DAY - 1f) ?: 100f
        }
        "Время изменено"
    }
    "tp" -> {
        require(p.size >= 4) { "Использование: /tp x y z" }
        fun coord(s: String, cur: Float): Float =
            if (s.startsWith("~")) cur + (s.removePrefix("~").toFloatOrNull() ?: 0f) else s.toFloat()
        val nx = coord(p[1], player.x)
        var ny = coord(p[2], player.y)
        val nz = coord(p[3], player.z)
        val surf = world.surfaceY(Math.floor(nx.toDouble()).toInt(), Math.floor(nz.toDouble()).toInt())
        if (surf >= 0 && ny < surf + 1f) ny = surf + 1.5f
        player.x = nx
        player.y = ny
        player.z = nz
        player.vx = 0f
        player.vy = 0f
        player.vz = 0f
        player.peakY = ny
        "Телепортация выполнена"
    }
    "give" -> {
        require(p.size >= 2) { "Использование: /give <предмет> [число]" }
        val q = p[1].lowercase()
        val def = Reg.def(q) ?: Reg.items.firstOrNull { !it.hidden && it.id != 0 && it.key.endsWith(q) }
        require(def != null) { "Предмет не найден: ${p[1]}" }
        val count = p.getOrNull(2)?.toIntOrNull()?.coerceIn(1, 2304) ?: 1
        val left = inv.add(ItemStack(def.id, count))
        if (left > 0) "Выдано ${def.name} ×${count - left} (инвентарь полон)" else "Выдано: ${def.name} ×$count"
    }
    else -> "Неизвестная команда. Введи /help"
}
