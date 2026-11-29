package com.kitchino.app.dishbatch.domain

import com.kitchino.app.dishbatch.data.DecisionType
import com.kitchino.app.dishbatch.data.DishBatchEntity

class VelocityDiscountDecision(
    private val portionsPerHour: Double?,
    private val base: DiscountDecisionProvider = ExpiryDiscountDecision()
) : DiscountDecisionProvider {

    override fun recommendAction(dishBatchEntity: DishBatchEntity, currentTime: Long): DiscountDecision {
        val baseDecision = base.recommendAction(dishBatchEntity, currentTime)

        val hoursToSellOut = SalesVelocity.calculateHoursToSellOut(
            dishBatchEntity.quantity, portionsPerHour
        )
        if (hoursToSellOut == null) return baseDecision

        val hoursUntilExpiry =
            (dishBatchEntity.expiresAt - currentTime) / SalesVelocity.MILLISECONDS_PER_HOUR

        return if (hoursToSellOut > hoursUntilExpiry) {
            when (baseDecision.decisionType) {
                DecisionType.NO_ACTION ->
                    DiscountDecision(
                        DecisionType.DISCOUNT, DiscountPercent.LIGHT,
                        "Не успеет продаться по текущему темпу"
                    )
                DecisionType.DISCOUNT ->
                    if (baseDecision.discountPercent == DiscountPercent.HEAVY) {
                        baseDecision
                    } else {
                        DiscountDecision(
                            DecisionType.DISCOUNT, DiscountPercent.HEAVY,
                            "Не успеет продаться по текущему темпу"
                        )
                    }
                DecisionType.WRITE_OFF -> baseDecision
            }
        } else {
            baseDecision
        }
    }
}
