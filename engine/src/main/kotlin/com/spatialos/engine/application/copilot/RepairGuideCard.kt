package com.spatialos.engine.application.copilot

/**
 * Immutable data model representing a single bilingual repair instruction card
 * designed for mechanics and automotive vocational training in Tamil Nadu.
 *
 * @param stepNumber 1-based sequential workflow step index.
 * @param titleEn English action title.
 * @param titleTa Tamil action title (தமிழ் தலைப்பு).
 * @param descriptionEn English step-by-step disassembly procedure.
 * @param descriptionTa Tamil step-by-step disassembly procedure (தமிழ் செயல்முறை).
 * @param toolRequiredEn Workshop tool description in English.
 * @param toolRequiredTa Workshop tool description in Tamil (தேவையான கருவி).
 * @param torqueSpecNm Tightening torque specification in Newton-meters (Nm), or null if not applicable.
 * @param cautionEn Safety caution or maintenance note in English.
 * @param cautionTa Safety caution or maintenance note in Tamil (எச்சரிக்கை).
 * @param targetPartName glTF sub-part node identifier to highlight and animate.
 */
data class RepairGuideCard(
    val stepNumber: Int,
    val titleEn: String,
    val titleTa: String,
    val descriptionEn: String,
    val descriptionTa: String,
    val toolRequiredEn: String,
    val toolRequiredTa: String,
    val torqueSpecNm: Float? = null,
    val cautionEn: String? = null,
    val cautionTa: String? = null,
    val targetPartName: String
) {
    /**
     * Serializes this card to a map for transmission across the Flutter platform channel.
     */
    fun toMap(): Map<String, Any?> = mapOf(
        "stepNumber" to stepNumber,
        "titleEn" to titleEn,
        "titleTa" to titleTa,
        "descriptionEn" to descriptionEn,
        "descriptionTa" to descriptionTa,
        "toolRequiredEn" to toolRequiredEn,
        "toolRequiredTa" to toolRequiredTa,
        "torqueSpecNm" to torqueSpecNm?.toDouble(),
        "cautionEn" to cautionEn,
        "cautionTa" to cautionTa,
        "targetPartName" to targetPartName
    )
}
