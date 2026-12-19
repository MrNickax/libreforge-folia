package com.willfp.libreforge.triggers.impl

import com.willfp.eco.core.cache.EcoCache
import com.willfp.libreforge.ProvidedHolder
import com.willfp.libreforge.holders
import com.willfp.libreforge.plugin
import com.willfp.libreforge.toDispatcher
import org.bukkit.entity.AbstractArrow
import org.bukkit.entity.LivingEntity
import org.bukkit.entity.Projectile
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.entity.EntityDamageEvent
import org.bukkit.event.entity.ProjectileLaunchEvent
import java.time.Duration
import java.util.UUID

/**
 * Metadata EcoPlus puts on a victim while one of its enchantments is damaging it.
 *
 * EcoPlus deals that damage as the owner's attack, so every attacker trigger here fired on it
 * with whatever the owner held when it landed. A player at one heart swapped to a Goliat sword
 * while a bolt or a trident of theirs flew, and the enchantment's blast took Goliat's x2.25. The
 * weapon that cast the effect already has its bonuses in that damage (EcoPlus works them out from
 * a copy of it), so attacker triggers leave a marked hit alone. Victim triggers still fire: the
 * victim's defences apply to any damage.
 */
internal const val ENCHANTMENT_DAMAGE_META = "ecoplus_enchantment_damage"

/**
 * Whether this hit is an EcoPlus enchantment's own damage, which attacker triggers must skip.
 */
internal val EntityDamageEvent.isEnchantmentDamage: Boolean
    get() = entity.hasMetadata(ENCHANTMENT_DAMAGE_META)

/**
 * The holders each arrow's or trident's shooter had when it was loosed.
 *
 * Arrow triggers used to dispatch to the shooter's holders at impact, so swapping the bow for a
 * sword while the arrow flew dropped the bow's effects and fired the sword's instead. The trident
 * triggers already kept their thrower's holders on the entity; arrows are shot far more often and
 * their metadata is never purged, so they are kept here for a minute instead, which outlasts any
 * flight. Tridents are kept too, for the triggers that take any projectile, such as headshot.
 */
internal object ShotHolders : Listener {
    private val holders: EcoCache<UUID, Collection<ProvidedHolder>> =
        EcoCache.builder<UUID, Collection<ProvidedHolder>>()
            .expireAfterWrite(Duration.ofMinutes(1))
            .build()

    /**
     * Takes the shooter's holders as the arrow or trident leaves, on the shooter's own thread.
     */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onLaunch(event: ProjectileLaunchEvent) {
        val arrow = event.entity as? AbstractArrow ?: return
        val shooter = arrow.shooter as? LivingEntity ?: return
        holders.put(arrow.uniqueId, shooter.toDispatcher().holders)
    }

    /**
     * The holders the projectile's shooter had when it was loosed, or null when it was never seen
     * leaving (spawned by a plugin, loosed before a reload), so the caller falls back to the
     * shooter's current holders.
     */
    fun of(projectile: Projectile): Collection<ProvidedHolder>? =
        holders.get(projectile.uniqueId)

    /**
     * Registers the launch listener once, from the first arrow trigger that is registered.
     */
    fun register() {
        plugin.eventManager.unregisterListener(this)
        plugin.eventManager.registerListener(this)
    }
}
