package com.spatialos.engine.application.copilot

import com.spatialos.engine.diagnostics.logging.EngineLogger
import com.spatialos.engine.scenegraph.animation.PartAnimator
import com.spatialos.engine.scenegraph.model.ModelRegistry

/**
 * Orchestrates the interactive, step-by-step mechanical disassembly procedure
 * for the SpatialOS AI Copilot.
 *
 * Mapped to the real primary mechanical components of the 3D model asset:
 * 1. Front Alloy Wheels (`WheelFrontL`, `WheelFrontR`)
 * 2. Carbon-Ceramic Brake Disc & Rotor (`WheelFrontLBrakeDisc`)
 * 3. Engine Bay Front Hood Panel (`BodyHood`)
 * 4. V6 Hybrid Powertrain Engine Block (`Engine`)
 * 5. Drivetrain Axle Assembly (`Axles`)
 * 6. Full 3D Exploded Inspection View (`BodyRoofPanel`, doors, wheels, chassis)
 *
 * @param modelRegistry Active 3D model repository for part selection & highlighting.
 * @param partAnimator Sub-part animation driver for progressive exploded view.
 */
class DisassemblyWorkflow(
    private val modelRegistry: ModelRegistry,
    private val partAnimator: PartAnimator
) {
    private val logTag = "DisassemblyWorkflow"

    val steps: List<RepairGuideCard> = listOf(
        RepairGuideCard(
            stepNumber = 1,
            titleEn = "Remove Front Alloy Wheels",
            titleTa = "முன் சக்கரங்களை அகற்றவும்",
            descriptionEn = "Using a 19mm deep-socket impact wrench, loosen the 5 lug nuts in a criss-cross star pattern. Slide the front alloy wheel assembly off the hub studs.",
            descriptionTa = "19 மிமீ சாக்கெட் கொண்டு 5 நட்டுகளையும் நட்சத்திர வடிவில் (criss-cross) தளர்த்தி சக்கரங்களை கழட்டவும்.",
            toolRequiredEn = "19mm Impact Socket / Torque Wrench",
            toolRequiredTa = "19 மிமீ சாக்கெட் / டார்க் ரெஞ்ச்",
            torqueSpecNm = 110.0f,
            cautionEn = "Caution: Ensure vehicle chassis is securely anchored on jack stands before loosening lug nuts.",
            cautionTa = "எச்சரிக்கை: ஜாக் ஸ்டாண்டில் வாகனம் உறுதியாக நிற்பதை உறுதிசெய்த பின்பே நட்டுகளை கழட்டவும்.",
            targetPartName = "WheelFrontL"
        ),
        RepairGuideCard(
            stepNumber = 2,
            titleEn = "Inspect Carbon-Ceramic Brake Rotor",
            titleTa = "பிரேக் ரோட்டாரை ஆய்வு செய்யவும்",
            descriptionEn = "Remove two 14mm caliper guide pin bolts. Swing the brake caliper clear of the disc and inspect rotor face for micro-cracks or heat discoloration.",
            descriptionTa = "14 மிமீ காலிபர் போல்ட்டுகளை கழற்றி பிரேக் டிஸ்க்கில் விரிசல்கள் அல்லது அதிக வெப்ப சேதங்கள் உள்ளதா என சோதிக்கவும்.",
            toolRequiredEn = "14mm Socket / Vernier Micrometer",
            toolRequiredTa = "14 மிமீ சாக்கெட் / வெர்னியர் மைக்ரோமீட்டர்",
            torqueSpecNm = 35.0f,
            cautionEn = "Never use petroleum-based solvents on carbon-ceramic brake discs; clean only with isopropyl alcohol.",
            cautionTa = "கார்பன்-செராமிக் பிரேக் டிஸ்க்குகளில் பெட்ரோலிய திரவங்களை பயன்படுத்தக் கூடாது.",
            targetPartName = "WheelFrontLBrakeDisc"
        ),
        RepairGuideCard(
            stepNumber = 3,
            titleEn = "Detach Engine Bay Front Hood Panel",
            titleTa = "முன் இன்ஜின் ஹூட் கவரை கழட்டவும்",
            descriptionEn = "Disconnect hood latch cable and release four 10mm hinge flange bolts. Lift the lightweight composite hood panel clear of the front cowl.",
            descriptionTa = "10 மிமீ போல்ட்டுகளை கழற்றி, முன் ஹூட் கவரை மேல்நோக்கி தூக்கி பத்திரமாக பிரிக்கவும்.",
            toolRequiredEn = "10mm Ratchet Wrench / Trim Tool",
            toolRequiredTa = "10 மிமீ ராட்செட் ஸ்பேனர் / டிரிம் டூல்",
            torqueSpecNm = 15.0f,
            cautionEn = "Support hood corners with padded foam to prevent scratching the carbon-fiber clear coat.",
            cautionTa = "கார்பன்-ஃபைபர் பரப்பு சேதமடையாமல் இருக்க மென்மையான அட்டையைப் பயன்படுத்தவும்.",
            targetPartName = "BodyHood"
        ),
        RepairGuideCard(
            stepNumber = 4,
            titleEn = "Inspect Powertrain Engine Block",
            titleTa = "ஹைப்ரிட் இன்ஜின் பிளாக்கை ஆய்வு செய்யவும்",
            descriptionEn = "Inspect primary aluminum engine block, cylinder head casings, and intake manifold. Verify wiring harness connections and engine mount damper torque.",
            descriptionTa = "அலுமினிய இன்ஜின் பிளாக், சிலிண்டர் ஹெட் மற்றும் வயரிங் இணைப்புகளில் கோளாறுகள் உள்ளதா என ஆய்வு செய்யவும்.",
            toolRequiredEn = "OBD-II Diagnostic Scanner & Multimeter",
            toolRequiredTa = "OBD-II ஸ்கேனர் & மல்டிமீட்டர்",
            torqueSpecNm = 55.0f,
            cautionEn = "Ensure hybrid high-voltage disconnect is engaged before servicing engine bay electrical harnesses.",
            cautionTa = "மின் இணைப்புகளை தொடுவதற்கு முன் உயர் மின்னழுத்த மெயின் சுவிட்சை ஆஃப் செய்யவும்.",
            targetPartName = "Engine"
        ),
        RepairGuideCard(
            stepNumber = 5,
            titleEn = "Detach Independent Drivetrain Axles",
            titleTa = "டிரைவ்ட்ரெய்ன் ஆக்ஸில் தண்டை பிரிக்கவும்",
            descriptionEn = "Unstake the 32mm axle spindle lock nut using a breaker bar. Slide splined CV axle shaft out of the transmission hub drive housing.",
            descriptionTa = "32 மிமீ ஆக்ஸில் நட்டை தளர்த்தி, டிரைவ்ட்ரெய்ன் ஆக்ஸில் தண்டை ஹப்பில் இருந்து வெளியே இழுக்கவும்.",
            toolRequiredEn = "32mm Deep Axle Nut Socket & Breaker Bar",
            toolRequiredTa = "32 மிமீ ஆக்ஸில் சாக்கெட் & பிரேக்கர் பார்",
            torqueSpecNm = 220.0f,
            cautionEn = "Do not over-extend inner tripod CV joints beyond 45 degrees to prevent bearing roller needle loss.",
            cautionTa = "CV ஜாயிண்டுகளை 45 டிகிரிக்கு மேல் வளைக்க வேண்டாம்.",
            targetPartName = "Axles"
        ),
        RepairGuideCard(
            stepNumber = 6,
            titleEn = "Full 3D Exploded Inspection View",
            titleTa = "முழு 3D விரிந்த பார்வை",
            descriptionEn = "All major vehicle and powertrain assemblies (Engine, Hood, Roof, Doors, Wheels, Suspension) are spatially exploded in 3D. Pinch parts to inspect or orbit around.",
            descriptionTa = "அனைத்து முக்கிய பாகங்களும் (இன்ஜின், ஹூட், கூரை, கதவுகள், சக்கரங்கள்) தனித்தனியாக பிரிக்கப்பட்டு காட்சியளிக்கின்றன.",
            toolRequiredEn = "SpatialOS AR Free-Hand Pinch & Touch Reticle",
            toolRequiredTa = "SpatialOS கை சைகை & தொடுதல்",
            torqueSpecNm = null,
            cautionEn = "Tap [ EXPLODE ] or [ Collapse ] to restore assembly to resting seat.",
            cautionTa = "மீண்டும் ஒன்றுசேர்க்க 'Explode / Collapse' பொத்தானைப் பயன்படுத்தவும்.",
            targetPartName = "BodyRoofPanel"
        )
    )

    /** Current active step index (0-based). */
    var currentStepIndex: Int = 0
        private set

    /** Total count of workflow disassembly steps. */
    val totalSteps: Int
        get() = steps.size

    /** Currently active repair guide card. */
    val currentCard: RepairGuideCard
        get() = steps[currentStepIndex]

    /** Optional listener invoked when step changes. */
    var onStepChanged: ((RepairGuideCard) -> Unit)? = null

    init {
        // Pre-register engine explosion offsets into animator
        MechanicalCatalog.registerDefaultExplosionOffsets(partAnimator)
    }

    /**
     * Advances to the next sequential disassembly step.
     */
    fun nextStep(): RepairGuideCard {
        if (currentStepIndex < steps.size - 1) {
            setStep(currentStepIndex + 1)
        }
        return currentCard
    }

    /**
     * Steps backward to the previous assembly step.
     */
    fun previousStep(): RepairGuideCard {
        if (currentStepIndex > 0) {
            setStep(currentStepIndex - 1)
        }
        return currentCard
    }

    /**
     * Directly transitions to workflow step [index].
     */
    fun setStep(index: Int) {
        val clamped = index.coerceIn(0, steps.size - 1)
        currentStepIndex = clamped
        val card = steps[clamped]

        // Trigger progressive disassembly animation
        if (clamped == steps.size - 1) {
            partAnimator.startExplode()
        } else if (clamped == 0) {
            partAnimator.startCollapse()
        }

        // Highlight active target part in Cyan
        val allModels = modelRegistry.getAllModels()
        if (allModels.isNotEmpty()) {
            val primaryModel = allModels[0]
            modelRegistry.selectPart(primaryModel.modelId, card.targetPartName)
            modelRegistry.highlightPart(card.targetPartName, 0xFF00E5FF.toInt())
        }

        onStepChanged?.invoke(card)
        EngineLogger.i(logTag, "Workflow transitioned to step ${card.stepNumber}/${steps.size}: ${card.targetPartName}")
    }

    /**
     * Resets workflow to step 1 and collapses assembly.
     */
    fun reset() {
        setStep(0)
        partAnimator.startCollapse()
    }
}
