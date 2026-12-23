package com.spatialos.engine.application.copilot

import com.spatialos.engine.core.math.Vector3f
import com.spatialos.engine.scenegraph.animation.PartAnimator

/**
 * Metadata definition for an individual mechanical component in the assembly catalog.
 */
data class MechanicalPartSpec(
    val partName: String,
    val displayNameEn: String,
    val displayNameTa: String,
    val material: String,
    val torqueSpec: String,
    val disassemblyOffset: Vector3f
) {
    fun toMap(): Map<String, Any?> = mapOf(
        "partName" to partName,
        "displayNameEn" to displayNameEn,
        "displayNameTa" to displayNameTa,
        "material" to material,
        "torqueSpec" to torqueSpec,
        "offsetX" to disassemblyOffset.x.toDouble(),
        "offsetY" to disassemblyOffset.y.toDouble(),
        "offsetZ" to disassemblyOffset.z.toDouble()
    )
}

/**
 * Industrial mechanical parts catalog containing physical specifications,
 * bilingual nomenclature, and disassembly explosion vectors mapped directly to the actual
 * 3D models bundled in the app (`models/engine.glb` - 101 nodes, and `models/helmet.glb`).
 */
object MechanicalCatalog {

    val CATALOG_PARTS: List<MechanicalPartSpec> = listOf(
        // === Real Parts in models/engine.glb (Concept Car Powertrain & Engine Assembly) ===
        MechanicalPartSpec(
            partName = "Engine",
            displayNameEn = "V6 Hybrid Powertrain Engine Block",
            displayNameTa = "ஹைப்ரிட் இன்ஜின் பிளாக்",
            material = "Die-Cast Aluminum / Gray Iron Sleeves",
            torqueSpec = "Engine Mounts: 55 Nm",
            disassemblyOffset = Vector3f(0f, 0.45f, 0f)
        ),
        MechanicalPartSpec(
            partName = "BodyHood",
            displayNameEn = "Engine Bay Front Hood Panel",
            displayNameTa = "முன் இன்ஜின் ஹூட் பேனல்",
            material = "Carbon-Composite / Aluminum Skin",
            torqueSpec = "Hinge Bolts: 15 Nm",
            disassemblyOffset = Vector3f(0f, 0.55f, -0.40f)
        ),
        MechanicalPartSpec(
            partName = "BodyRoofPanel",
            displayNameEn = "Aerodynamic Carbon Roof Panel",
            displayNameTa = "மேற்கூரை கார்பன் பேனல்",
            material = "Lightweight Woven Carbon Fiber",
            torqueSpec = "Roof Latches: 18 Nm",
            disassemblyOffset = Vector3f(0f, 0.65f, 0f)
        ),
        MechanicalPartSpec(
            partName = "WheelFrontL",
            displayNameEn = "Front Left Alloy Wheel Assembly",
            displayNameTa = "முன் இடது சக்கர அசெம்பிளி",
            material = "Forged Magnesium-Alloy Rim",
            torqueSpec = "Lug Nuts: 110 Nm (Torque Star)",
            disassemblyOffset = Vector3f(-0.60f, 0f, 0f)
        ),
        MechanicalPartSpec(
            partName = "WheelFrontR",
            displayNameEn = "Front Right Alloy Wheel Assembly",
            displayNameTa = "முன் வலது சக்கர அசெம்பிளி",
            material = "Forged Magnesium-Alloy Rim",
            torqueSpec = "Lug Nuts: 110 Nm (Torque Star)",
            disassemblyOffset = Vector3f(0.60f, 0f, 0f)
        ),
        MechanicalPartSpec(
            partName = "WheelRearL",
            displayNameEn = "Rear Left Alloy Wheel Assembly",
            displayNameTa = "பின் இடது சக்கர அசெம்பிளி",
            material = "Forged Magnesium-Alloy Rim",
            torqueSpec = "Lug Nuts: 110 Nm (Torque Star)",
            disassemblyOffset = Vector3f(-0.60f, 0f, 0f)
        ),
        MechanicalPartSpec(
            partName = "WheelRearR",
            displayNameEn = "Rear Right Alloy Wheel Assembly",
            displayNameTa = "பின் வலது சக்கர அசெம்பிளி",
            material = "Forged Magnesium-Alloy Rim",
            torqueSpec = "Lug Nuts: 110 Nm (Torque Star)",
            disassemblyOffset = Vector3f(0.60f, 0f, 0f)
        ),
        MechanicalPartSpec(
            partName = "WheelFrontLBrakeDisc",
            displayNameEn = "Front Left Carbon-Ceramic Brake Rotor",
            displayNameTa = "முன் பிரேக் டிஸ்க் ரோட்டார்",
            material = "Carbon-Silicon Carbide (C/SiC)",
            torqueSpec = "Caliper Mount: 35 Nm",
            disassemblyOffset = Vector3f(-0.40f, 0f, 0f)
        ),
        MechanicalPartSpec(
            partName = "WheelFrontRBrakeDisc",
            displayNameEn = "Front Right Carbon-Ceramic Brake Rotor",
            displayNameTa = "முன் பிரேக் டிஸ்க் ரோட்டார்",
            material = "Carbon-Silicon Carbide (C/SiC)",
            torqueSpec = "Caliper Mount: 35 Nm",
            disassemblyOffset = Vector3f(0.40f, 0f, 0f)
        ),
        MechanicalPartSpec(
            partName = "Axles",
            displayNameEn = "Independent Suspension Drivetrain Axles",
            displayNameTa = "டிரைவ்ட்ரெய்ன் ஆக்ஸில் தண்டு",
            material = "Chromoly High-Strength Alloy Steel",
            torqueSpec = "Axle Nut: 220 Nm",
            disassemblyOffset = Vector3f(0f, -0.30f, 0f)
        ),
        MechanicalPartSpec(
            partName = "BodyDoorLColor1",
            displayNameEn = "Driver Side Door Assembly (Left)",
            displayNameTa = "ஓட்டுநர் இடது கதவு",
            material = "Sheet Aluminum Alloy 6000 Series",
            torqueSpec = "Door Hinge: 28 Nm",
            disassemblyOffset = Vector3f(-0.70f, 0f, 0f)
        ),
        MechanicalPartSpec(
            partName = "BodyDoorRColor1",
            displayNameEn = "Passenger Side Door Assembly (Right)",
            displayNameTa = "பயணி வலது கதவு",
            material = "Sheet Aluminum Alloy 6000 Series",
            torqueSpec = "Door Hinge: 28 Nm",
            disassemblyOffset = Vector3f(0.70f, 0f, 0f)
        ),
        MechanicalPartSpec(
            partName = "BodyWindshield",
            displayNameEn = "Laminated Safety Windshield Glass",
            displayNameTa = "விண்ட்ஷீல்டு கண்ணாடி",
            material = "Acoustic PVB Laminated Glass",
            torqueSpec = "Urethane Sealant",
            disassemblyOffset = Vector3f(0f, 0.45f, -0.25f)
        ),
        MechanicalPartSpec(
            partName = "InteriorDashMid",
            displayNameEn = "Digital Cockpit Instrument Dashboard",
            displayNameTa = "டாஷ்போர்டு பேனல்",
            material = "Soft-Touch Polyurethane / Magnesium Core",
            torqueSpec = "Snap-fit Clip / 8 Nm",
            disassemblyOffset = Vector3f(0f, 0.30f, -0.15f)
        ),
        MechanicalPartSpec(
            partName = "InteriorSeatsColor1",
            displayNameEn = "Ergonomic Carbon Bucket Seats",
            displayNameTa = "ரேசிங் பக்கெட் இருக்கைகள்",
            material = "Alcantara over Carbon Monocoque",
            torqueSpec = "Floor Seat Rails: 42 Nm",
            disassemblyOffset = Vector3f(0f, 0.35f, 0.20f)
        ),
        MechanicalPartSpec(
            partName = "BodyUnderside",
            displayNameEn = "Reinforced Chassis Skid Plate",
            displayNameTa = "சேஸ் அண்டர்பாடி தட்டு",
            material = "High-Tensile Steel & Kevlar Shield",
            torqueSpec = "Chassis Fasteners: 50 Nm",
            disassemblyOffset = Vector3f(0f, -0.25f, 0f)
        ),

        // === Real Parts in models/helmet.glb ===
        MechanicalPartSpec(
            partName = "node_damagedHelmet_-6514",
            displayNameEn = "Tactical Combat Helmet Visor & Shell",
            displayNameTa = "பாதுகாப்பு போர் ஹெல்மெட்",
            material = "Titanium-Polycarbonate Ballistic Weave",
            torqueSpec = "Visor Mount: 6 Nm",
            disassemblyOffset = Vector3f(0f, 0.20f, 0f)
        ),

        // === Commercial Jet Turbofan Engine (models/turbofan.glb) ===
        MechanicalPartSpec(
            partName = "blades",
            displayNameEn = "High-Pressure Turbine Rotor Blades",
            displayNameTa = "உயர் அழுத்த டர்பைன் பிளேடுகள்",
            material = "Single-Crystal Inconel 718 Superalloy",
            torqueSpec = "Rotor Retention Nut: 65 Nm",
            disassemblyOffset = Vector3f(0f, 0f, 0.55f)
        ),
        MechanicalPartSpec(
            partName = "turbine_hull",
            displayNameEn = "Outer Turbofan Bypass Casing & Cowl",
            displayNameTa = "வெளிப்புற டர்போபேன் கேசிங்",
            material = "Carbon-Composite / Titanium Matrix",
            torqueSpec = "Flange Fasteners: 28 Nm",
            disassemblyOffset = Vector3f(0f, 0.60f, 0f)
        ),
        MechanicalPartSpec(
            partName = "flaps_ring",
            displayNameEn = "Variable Stator Guide Vane Synchronizing Ring",
            displayNameTa = "ஸ்டேட்டர் வழிகாட்டி வளையம்",
            material = "Aero-Grade Titanium Ti-6Al-4V",
            torqueSpec = "Actuator Link: 18 Nm",
            disassemblyOffset = Vector3f(0f, 0f, 0.35f)
        ),
        MechanicalPartSpec(
            partName = "flaps_stabiliser",
            displayNameEn = "Aerodynamic Bypass Flow Stabilizer Vanes",
            displayNameTa = "பாய்வு நிலைப்படுத்தி இறக்கைகள்",
            material = "Precision-Forged Aluminum-Lithium",
            torqueSpec = "Mounting Pins: 22 Nm",
            disassemblyOffset = Vector3f(0f, 0f, -0.35f)
        ),
        MechanicalPartSpec(
            partName = "pistons",
            displayNameEn = "Hydraulic Thrust Reverser Actuators",
            displayNameTa = "ஹைட்ராலிக் ஆக்சுவேட்டர்கள்",
            material = "High-Strength Stainless Steel 15-5 PH",
            torqueSpec = "Hydraulic Fitting: 45 Nm",
            disassemblyOffset = Vector3f(0.40f, 0f, 0f)
        ),
        MechanicalPartSpec(
            partName = "tubes",
            displayNameEn = "High-Pressure Fuel & Hydraulic Lines",
            displayNameTa = "எரிபொருள் மற்றும் ஹைட்ராலிக் குழாய்கள்",
            material = "Seamless Annealed Stainless Steel 321",
            torqueSpec = "Banjo Bolts: 20 Nm",
            disassemblyOffset = Vector3f(0f, 0.45f, 0f)
        ),
        MechanicalPartSpec(
            partName = "pipe_big",
            displayNameEn = "Primary Core Fuel Delivery Manifold",
            displayNameTa = "முக்கிய எரிபொருள் விநியோக குழாய்",
            material = "High-Temp Inconel 625",
            torqueSpec = "Manifold Union: 32 Nm",
            disassemblyOffset = Vector3f(0f, -0.45f, 0f)
        ),

        // === Disassembled V8 Engine Block (models/v8_engine.glb) ===
        MechanicalPartSpec(
            partName = "spiruoklytes",
            displayNameEn = "High-RPM Dual Valve Springs",
            displayNameTa = "இரட்டை வால்வு ஸ்பிரிங்குகள்",
            material = "Silicon-Chromium Spring Steel (ASTM A877)",
            torqueSpec = "Preload: 350 N",
            disassemblyOffset = Vector3f(0f, 0.30f, 0f)
        ),
        MechanicalPartSpec(
            partName = "voztuvas",
            displayNameEn = "Precision Intake & Exhaust Valves",
            displayNameTa = "உறிஞ்சும் மற்றும் வெளியேற்றும் வால்வுகள்",
            material = "Titanium-Aluminide / Stellite Facing",
            torqueSpec = "Lash Clearance: 0.25 mm",
            disassemblyOffset = Vector3f(0f, 0.40f, 0f)
        ),
        MechanicalPartSpec(
            partName = "voztuvo koja",
            displayNameEn = "High-Lubricity Valve Guide Stems",
            displayNameTa = "வால்வு வழிகாட்டி தண்டுகள்",
            material = "Sintered Phosphor Bronze Alloy",
            torqueSpec = "Guide Fit: 0.04 mm Press",
            disassemblyOffset = Vector3f(0f, 0.25f, 0f)
        ),
        MechanicalPartSpec(
            partName = "voztuvas_6",
            displayNameEn = "Cylinder 6 Titanium Valve Assembly",
            displayNameTa = "சிலிண்டர் 6 டைட்டானியம் வால்வு",
            material = "Titanium-Aluminide Alloy",
            torqueSpec = "Lash Clearance: 0.25 mm",
            disassemblyOffset = Vector3f(0f, 0.40f, 0f)
        ),

        // === Toyota 2JZ-GTE Inline-6 Engine (models/toyota_2jz.glb) ===
        MechanicalPartSpec(
            partName = "Toyota2JZ",
            displayNameEn = "Toyota 2JZ-GTE Engine Core Block",
            displayNameTa = "டொயோட்டா 2JZ இன்ஜின் கோர் பிளாக்",
            material = "Cast Iron Cylinder Block / Aluminum Head",
            torqueSpec = "Head Studs: 85 Nm (ARP Specs)",
            disassemblyOffset = Vector3f(0f, 0f, 0f)
        ),
        MechanicalPartSpec(
            partName = "Object_2",
            displayNameEn = "CT12B Twin Turbochargers Assembly",
            displayNameTa = "இரட்டை டர்போசார்ஜர் அசெம்பிளி",
            material = "Ceramic Turbine Wheels / Inconel 713C",
            torqueSpec = "Turbo Manifold Studs: 48 Nm",
            disassemblyOffset = Vector3f(0.50f, 0.15f, 0f)
        ),
        MechanicalPartSpec(
            partName = "Object_3",
            displayNameEn = "DOHC 24-Valve Camshaft Valve Cover",
            displayNameTa = "கேம்ஷாஃப்ட் வால்வு கவர்",
            material = "Die-Cast Magnesium Alloy",
            torqueSpec = "Cover Bolts: 12 Nm",
            disassemblyOffset = Vector3f(0f, 0.40f, 0f)
        ),
        MechanicalPartSpec(
            partName = "Object_4",
            displayNameEn = "Tuned Intake Plenum & Runner Manifold",
            displayNameTa = "இன்டேக் மேனிஃபோல்ட் அசெம்பிளி",
            material = "Cast Aluminum Alloy",
            torqueSpec = "Plenum Bolts: 22 Nm",
            disassemblyOffset = Vector3f(-0.45f, 0.10f, 0f)
        ),

        // === Legacy V4 Internal Engine Components (Backward Compatible) ===
        MechanicalPartSpec(
            partName = "HeadBolts",
            displayNameEn = "M8 Hex Cylinder Head Bolts (x4)",
            displayNameTa = "M8 ஹெக்ஸ் சிலிண்டர் ஹெட் போல்ட்டுகள் (x4)",
            material = "High-Tensile Steel Grade 10.9",
            torqueSpec = "22 Nm (Diagonal Sequence)",
            disassemblyOffset = Vector3f(0f, 0.45f, 0f)
        ),
        MechanicalPartSpec(
            partName = "CylinderHead",
            displayNameEn = "Cylinder Head Cover",
            displayNameTa = "சிலிண்டர் ஹெட் கவர்",
            material = "Die-Cast Aluminum Alloy A380",
            torqueSpec = "22 Nm",
            disassemblyOffset = Vector3f(0f, 0.32f, 0f)
        ),
        MechanicalPartSpec(
            partName = "HeadGasket",
            displayNameEn = "Cylinder Head Gasket",
            displayNameTa = "சிலிண்டர் ஹெட் கேஸ்கட்",
            material = "Multi-Layer Steel (MLS)",
            torqueSpec = "Crush-to-fit (Single Use)",
            disassemblyOffset = Vector3f(0f, 0.25f, 0f)
        ),
        MechanicalPartSpec(
            partName = "SparkPlug",
            displayNameEn = "NGK Iridium Spark Plug",
            displayNameTa = "ஸ்பார்க் பிளக்",
            material = "Iridium Core / High-Alumina Ceramic",
            torqueSpec = "18 Nm",
            disassemblyOffset = Vector3f(0.12f, 0.38f, 0.05f)
        ),
        MechanicalPartSpec(
            partName = "PistonAssembly",
            displayNameEn = "Piston & Connecting Rod Assembly",
            displayNameTa = "பிஸ்டன் & கனெக்டிங் ராட் அசெம்பிளி",
            material = "Forged Aluminum 4032 / Cr-Mo Steel",
            torqueSpec = "35 Nm (Big End Bolts)",
            disassemblyOffset = Vector3f(0f, 0.12f, -0.30f)
        ),
        MechanicalPartSpec(
            partName = "Crankcase",
            displayNameEn = "Engine Crankcase Engine Block",
            displayNameTa = "இன்ஜின் க்ரான்க்கேஸ் பிளாக்",
            material = "Grey Cast Iron Class 35",
            torqueSpec = "Structural Base",
            disassemblyOffset = Vector3f(0f, 0f, 0f)
        )
    )

    /**
     * Registers all catalog disassembly explosion offsets directly into [partAnimator].
     */
    fun registerDefaultExplosionOffsets(partAnimator: PartAnimator) {
        for (part in CATALOG_PARTS) {
            partAnimator.registerDisassemblyOffset(part.partName, part.disassemblyOffset)
        }
    }

    /**
     * Strips 3D export suffixes such as '_0', '_9', '.001', or '_cleaned'
     * while preserving meaningful component base identifiers.
     */
    fun stripExportSuffix(name: String): String {
        return name
            .replace(Regex("(_\\d+|\\.\\d+(_\\d+)?)$"), "")
            .trim()
    }

    /**
     * Sanitizes non-ASCII characters (such as Lithuanian 'ž' in V8 engine node names)
     * and strips corrupted replacement characters to ensure crisp 2D badge text rendering.
     */
    fun sanitizeNodeName(rawName: String): String {
        return rawName
            .replace("\u017E", "z")  // ž -> z
            .replace("\u017D", "Z")  // Ž -> Z
            .replace("\u0161", "s")  // š -> s
            .replace("\u0160", "S")  // Š -> S
            .replace("\uFFFD", "")   // Strip Unicode replacement character
            .trim()
    }

    /**
     * Finds a part specification by its [partName].
     * Supports exact match, non-ASCII sanitization, suffix stripping, and prefix matching.
     */
    fun findPart(partName: String): MechanicalPartSpec? {
        val sanitized = sanitizeNodeName(partName)
        val baseName = stripExportSuffix(sanitized)

        return CATALOG_PARTS.firstOrNull { 
            it.partName.equals(partName, ignoreCase = true) ||
            it.partName.equals(sanitized, ignoreCase = true) ||
            it.partName.equals(baseName, ignoreCase = true) ||
            (it.partName.length >= 4 && (baseName.startsWith(it.partName, ignoreCase = true) || sanitized.startsWith(it.partName, ignoreCase = true)))
        }
    }

    /**
     * Resolves a known part or dynamically generates a spec for ANY imported .glb node.
     */
    fun resolveOrGenerate(partName: String): MechanicalPartSpec {
        val sanitized = sanitizeNodeName(partName)
        return findPart(sanitized) ?: generateSyntheticSpec(sanitized)
    }

    /**
     * Dynamically generates a clean, title-cased mechanical specification for uncataloged parts.
     */
    fun generateSyntheticSpec(nodeName: String, centroid: Vector3f = Vector3f.ZERO): MechanicalPartSpec {
        val sanitized = sanitizeNodeName(nodeName)
        val baseName = stripExportSuffix(sanitized)
        val targetName = if (baseName.isNotBlank() && !baseName.equals("Object", ignoreCase = true)) baseName else sanitized

        val cleanName = targetName
            .replace(Regex("([a-z])([A-Z])"), "$1 $2")
            .replace(Regex("([a-zA-Z])([0-9])"), "$1 $2")
            .replace('_', ' ')
            .replace('-', ' ')
            .trim()
            .split(" ")
            .filter { it.isNotBlank() }
            .joinToString(" ") { it.replaceFirstChar { char -> char.uppercase() } }

        return MechanicalPartSpec(
            partName = sanitized,
            displayNameEn = cleanName,
            displayNameTa = "பாகம்: $cleanName",
            material = "High-Strength Alloy Component",
            torqueSpec = "Torque Spec: 45 Nm",
            disassemblyOffset = centroid
        )
    }
}
