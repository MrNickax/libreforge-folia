package com.willfp.libreforge.triggers.impl

import com.willfp.libreforge.toDispatcher
import com.willfp.libreforge.triggers.Trigger
import com.willfp.libreforge.triggers.TriggerData
import com.willfp.libreforge.triggers.TriggerParameter
import org.bukkit.entity.AbstractArrow
import org.bukkit.entity.LivingEntity
import org.bukkit.entity.Player
import org.bukkit.entity.Trident
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.entity.EntityDamageByEntityEvent

object TriggerBowAttack : Trigger("bow_attack") {
    override val description = "Fires when the player hits an entity with an arrow."

    override val categories = setOf("combat")

    override val parameterDescriptions = mapOf(
        TriggerParameter.VICTIM to "The entity that was hit by the arrow.",
        TriggerParameter.LOCATION to "The victim's location at impact.",
        TriggerParameter.VELOCITY to "The velocity of the arrow at impact.",
        TriggerParameter.PROJECTILE to "The arrow that hit the entity.",
        TriggerParameter.VALUE to "The damage dealt."
    )

    override val parameters = setOf(
        TriggerParameter.PLAYER,
        TriggerParameter.VICTIM,
        TriggerParameter.EVENT,
        TriggerParameter.LOCATION,
        TriggerParameter.PROJECTILE,
        TriggerParameter.VELOCITY,
        TriggerParameter.VALUE
    )
    
    override fun postRegister() {
        ShotHolders.register()
    }

    /**
     * Fires the shooter's arrow effects, with the holders they had when the arrow was loosed:
     * swapping the bow for another weapon mid-flight no longer trades the bow's effects for that
     * weapon's. An EcoPlus enchantment's own damage is skipped, its weapon's bonuses already in it.
     */
    @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
    fun handle(event: EntityDamageByEntityEvent) {
        val arrow = event.damager
        val victim = event.entity as? LivingEntity ?: return

        if (arrow !is AbstractArrow || arrow is Trident) {
            return
        }

        if (event.isEnchantmentDamage) {
            return
        }

        val shooter = arrow.shooter as? LivingEntity ?: return

        this.dispatch(
            shooter.toDispatcher(),
            TriggerData(
                player = shooter as? Player,
                victim = victim,
                location = victim.location,
                event = event,
                velocity = arrow.velocity,
                projectile = arrow,
                value = event.finalDamage
            ),
            forceHolders = ShotHolders.of(arrow)
        )
    }
}
