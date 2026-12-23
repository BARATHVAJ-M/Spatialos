SpatialOS — Technical architecture
treeview.studio
I would design SpatialOS around one central principle:

Build the spatial foundation once; let different applications and use cases operate on top of it.

That means you should not build a separate AR system for education, a separate spatial system for hospitals and another one for tourism. They should reuse the same core capabilities.
1. First, define what SpatialOS actually is
I recommend defining it as:

SpatialOS is a modular, AI-enabled spatial computing platform that provides a common spatial environment, interaction system, information layer and application framework across different devices and use cases.

It should work on:
- Android phones and tablets.
- VR headsets.
- AR/MR headsets.
- Windows and Linux computers.
- Web browsers.
- Future spatial devices.
It should not depend on one particular headset, application or industry.

There is one important architectural decision: do not build a completely new operating system from scratch initially.

Build an OS-like software platform on top of existing operating systems. It can eventually become a deeper system-level platform if the technology justifies it.

Think of Android as the foundation initially, while SpatialOS provides the spatial environment, common services, application lifecycle, intelligence and interaction.
2. The complete architecture
I would divide SpatialOS into 12 technical subsystems.
01. SpatialOS Experience Layer

Home environment • Windows • Panels • Navigation • Notifications
02. Application & Interaction Framework

App runtime • UI framework • Input • Gestures • Voice • Developer SDK
03. Spatial Runtime

Tracking • Coordinates • Anchors
04. World Model

Objects • Places • Relationships
05. Rendering Engine

3D • AR • VR • MR
06. Perception Engine

Vision • Depth • Scene understanding
07. AI Context Engine

Reasoning • Memory • Agents
08. Information System

Documents • Media • Knowledge
09. Platform Services

Storage • Synchronisation • Identity • Permissions • Networking • Plugin system
10. Device Abstraction Layer

Android • Windows • Linux • XR runtimes • Cameras • Sensors • Displays
11. Security, privacy and safety — cross-platform

Permission boundaries • Data isolation • Consent • Audit logs
12. Developer ecosystem

SDK • APIs • Templates • Plugin registry • Documentation • Testing tools
These are logical subsystems, not necessarily 12 separate applications or servers. They can initially live inside one application and be separated as the platform matures.

Let's break down what you actually need to engineer.
3. The 12 technical subsystems
01 — SpatialOS experience layer
treeview.studio
This is what the user sees and interacts with.

Build:
- Spatial home screen.
- Floating application windows.
- 2D and 3D panels.
- Spatial task switcher.
- Notifications.
- App launcher.
- Workspace management.
- Contextual menus.
- Multitasking.
- User profiles and preferences.
Important: don't make everything 3D. Documents, settings, lists and forms should remain ordinary 2D interfaces when that is more useful.

The experience layer should decide how content is presented based on device capability and context.
02 — Application and interaction framework
This is the foundation for creating applications that work inside SpatialOS.

You need:
- App lifecycle management.
- Window and panel management.
- UI component library.
- Gesture recognition interfaces.
- Touch and controller input.
- Voice input.
- Keyboard and pointer support.
- Accessibility services.
- App-to-app communication.
Create a unified interaction API so an application doesn't need to implement completely different input logic for phones, headsets and desktops.
03 — Spatial runtime
note.com
This is one of the most important subsystems.

It understands where the user and virtual content are in a 3D environment.

Technical requirements:
- 3DoF and 6DoF tracking.
- Camera pose estimation.
- Coordinate systems.
- Spatial anchors.
- Plane detection.
- Hit testing.
- World alignment.
- Anchor persistence.
- Tracking-loss recovery.
- Coordinate transformation.
For example, suppose a user places an information panel next to a classroom door.

The system needs to remember:
- Which physical environment it belongs to.
- Its position and orientation.
- Its size.
- Its relationship to the classroom.
- How to restore it when the application is reopened.
Do not build your own SLAM algorithm in the first version. Use existing device capabilities through a spatial runtime abstraction.
04 — World model / Spatial database
Most important foundational architecture decision
news.mit.edu
This is what makes SpatialOS more than an ordinary AR application.

You need a persistent digital representation of the environment.

For example:
Spatial World
│
├── Campus
│   ├── Building A
│   │   ├── Floor 1
│   │   │   ├── Classroom 101
│   │   │   ├── Laboratory
│   │   │   └── Library
│   │   │
│   │   └── Floor 2
│   │
│   └── Building B
│
└── User Workspace
    ├── Panel 1
    ├── 3D Model
    ├── Document
    └── Application Window
But a hierarchy alone is not enough. You also need a graph of relationships.

For example:
- Classroom 101 belongs to Building A.
- Classroom 101 is on Floor 1.
- A timetable belongs to Classroom 101.
- A notice is visible to students in that department.
- A 3D model is associated with a particular engineering lesson.
Each spatial entity should have:
Property	Example
Entity ID	room_101
Type	classroom
Position	3D transform or anchor reference
Parent	building_a
Relationships	has_timetable, belongs_to
Metadata	Name, department, description
Permissions	Who can view or edit
Content references	Images, documents, models
My recommendation: develop a spatial entity graph with a coordinate-frame system, rather than storing everything as unrelated 3D objects.

For interchange of complex 3D scenes, study OpenUSD. It supports hierarchical scene descriptions, properties, relationships, layers and composition. It is a useful foundation for exchanging complex scene data, although you don't need to make it your entire live spatial database. Universal Scene Description 26.11 documentation+1

05 — Rendering engine
habr.com
This displays spatial content.

You need:
- 3D scene rendering.
- 2D UI rendering.
- Materials and lighting.
- Camera rendering.
- Transparency.
- Text rendering.
- 3D model loading.
- Animation.
- Multi-view stereo rendering.
- Performance optimisation.
Your platform should support different rendering backends instead of tying all applications to one engine.

A sensible starting combination:
- Three.js for browser-based 3D.
- WebGL initially, WebGPU where supported.
- Native rendering integrations later.
- Unity or Godot for selected advanced experiences, not as a mandatory dependency for every application.
06 — Perception engine
This system interprets the environment.

Capabilities include:
- Object recognition.
- Image recognition.
- Scene understanding.
- Plane and surface detection.
- Depth estimation.
- Spatial segmentation.
- Text recognition.
- Image and video understanding.
Example:

The camera sees a wall. The perception engine identifies a suitable surface. The spatial runtime determines its position. The world model stores the relationship. The experience layer displays an information panel.

ARCore provides useful capabilities such as depth and scene semantics, including classifications of outdoor scene regions. Google for Developers+1

07 — AI context engine
linkedin.com
This is where your AI project connects to SpatialOS.

Do not simply insert a chatbot into the interface.

Build a context engine that can understand:
- Current user.
- Current location or virtual environment.
- Currently selected object.
- Open application.
- Relevant documents.
- User's permissions.
- Current activity.
- Previous interactions where permitted.
Example:

User selects an engine model and asks, "Explain this."

The AI should receive the selected model's identity, its component hierarchy, relevant educational content and the current interaction context.

This is called contextual intelligence.

Your AI system should have:
1. LLM interface and model routing.
2. Context retrieval.
3. Memory and knowledge management.
4. Multimodal input processing.
5. Tool and application APIs.
6. Permission checking.
7. Response generation.
Keep this engine independent of any particular LLM. Local models and cloud models should be interchangeable.
08 — Information and knowledge system
This stores and retrieves the information used by applications.

Technical components:
- Document management.
- Image and video management.
- 3D asset library.
- Search engine.
- Metadata indexing.
- Semantic search.
- Vector database.
- Knowledge graph.
- Content versioning.
- Offline caching.
For example, a hospital, university and tourist site should be able to store different types of information without changing the underlying SpatialOS architecture.
09 — Platform services
These services support everything else.
- User identity.
- Authentication.
- Application registry.
- Local database.
- Cloud synchronisation.
- Real-time messaging.
- File storage.
- Notifications.
- Logging.
- Analytics.
- API gateway.
- Plugin management.
Make offline operation a first-class design requirement. The platform should retain local spatial data and cached content even when an internet connection is unavailable.
10 — Device abstraction layer
This prevents SpatialOS from being locked to one device.

Define interfaces for:
- Camera.
- Position tracking.
- Depth sensors.
- Displays.
- Microphones.
- Audio output.
- Controllers.
- Hand tracking.
- Device capabilities.
For XR interoperability, investigate OpenXR. It provides a common application-to-runtime interface for XR devices and runtimes. The Khronos Group+1


For browser-based immersive experiences, investigate WebXR. It exposes immersive VR/AR sessions and tracking-related interfaces, subject to browser and device support. W3C+1

11 — Security and privacy
This cannot be an afterthought.

Spatial systems can collect highly sensitive information, including camera views, room layouts, location, movement and personal behaviour.

You need:
- Explicit camera and microphone permissions.
- Spatial data access permissions.
- Per-application data isolation.
- Local-first storage options.
- Encrypted communications.
- User-controlled memory.
- Permission revocation.
- Audit trails.
- Secure application signing.
- Clear indicators when sensors are active.
For example, an educational application should not automatically have access to every room, document or spatial record belonging to a user.
12 — Developer ecosystem
Eventually, other developers should be able to create SpatialOS applications without understanding its entire internal architecture.

Build:
- SpatialOS SDK.
- Application API.
- Spatial entity API.
- Rendering API.
- Context API.
- Input API.
- Asset import tools.
- App templates.
- Simulator.
- Debugging tools.
- Developer documentation.
This is what allows SpatialOS to grow beyond the applications you personally create.
4. Recommended technology stack
Now let's translate the architecture into actual technologies.

I would avoid using one language or framework for everything. Each subsystem has different technical requirements.
Subsystem	Recommended technology
Android platform shell	Kotlin
Desktop shell later	Tauri or native desktop
Web application framework	React + TypeScript
3D rendering	Three.js
3D asset format	glTF / GLB
Complex scene interchange	OpenUSD
Mobile AR	ARCore
Cross-device XR	OpenXR
Browser XR	WebXR
Spatial mathematics	Three.js math / Eigen
Spatial database	PostgreSQL + PostGIS
Local database	SQLite
Knowledge graph	PostgreSQL relationships initially
Semantic search	pgvector
Backend	Python FastAPI or Node.js
Real-time communication	WebSockets
Event system	Lightweight internal event bus initially
AI orchestration	Python
AI models	Pluggable local/cloud LLMs
Computer vision	OpenCV
Model deployment	ONNX Runtime where suitable
Authentication	OAuth 2.0 / OpenID Connect
API documentation	OpenAPI
Development environment	Git + Docker
A few important distinctions:

OpenXR is not your rendering engine. It is an interface between applications and XR runtimes.

ARCore is not your SpatialOS. It provides device-level AR capabilities that your spatial runtime can use.

OpenUSD is not your spatial database. It is a scene-description and interchange technology.

An LLM is not your AI architecture. It is one component of your context and reasoning engine.

These distinctions will prevent you from building your platform around a tool that was designed to solve only one part of the problem.
5. The core data architecture you should design first
I would make the SpatialOS data model one of your first serious engineering tasks.

Consider a common spatial object:
Spatial Entity: classroom_101
Example entity
One representation that multiple applications can use
Field	Value
ID	classroom_101
Type	room
World	college_campus
Parent	building_a_floor_1
Anchor	anchor_9281
Position	Local 3D transform
Name	Classroom 101
Content	Timetable, images, notices
Access	Students and faculty
Applications can use this same entity:
- Navigation app: finds the room.
- Education app: displays its lessons.
- Noticeboard app: displays announcements.
- Spatial assistant: answers questions about it.
- Campus directory: shows its details.
This is the architectural advantage you want: one spatial foundation, many independent applications.

I would establish five fundamental data structures:
1. World: a physical, virtual or mixed environment.
2. Entity: an identifiable object, location, person-associated resource or application element.
3. Anchor: a stable spatial reference.
4. Relationship: how entities are connected.
5. Context: what the current user, application and environment are doing.
Also establish coordinate conventions early: metres as units, a documented axis convention, parent-child transforms, world/local coordinate frames, timestamps and coordinate-system versioning.

A major technical challenge will be maintaining consistent spatial identity across devices. A phone and a headset must not independently create conflicting representations of the same classroom or wall panel.
6. How the system should communicate internally
Don't tightly connect every subsystem to every other subsystem.

Use well-defined APIs and events.

For example:
Camera detects a surface
          |
          v
Perception Engine
          |
          v
Spatial Runtime
          |
          v
Anchor Created Event
          |
          v
World Model
          |
          v
Context Engine
          |
          v
Application Interface
          |
          v
Spatial Content Displayed
An event might look conceptually like this:
{
  "event": "spatial.anchor.created",
  "world_id": "campus_01",
  "anchor_id": "anchor_9281",
  "entity_id": "classroom_101",
  "timestamp": "2026-12-09T12:00:00Z"
}
The important thing is that the perception engine doesn't need to know which application is displaying the result.

Likewise, the application doesn't need to know how the underlying camera tracking algorithm works.

That separation is what makes the architecture reusable.
7. A developer API for SpatialOS
Eventually, developers should be able to write applications like this:
const world = await SpatialOS.world.getCurrent();

const room = await SpatialOS.entities.get(
  "classroom_101"
);

const anchor = await SpatialOS.anchors.create({
  world,
  position: { x: 0, y: 1.5, z: -2 }
});

await SpatialOS.ui.createPanel({
  title: "Classroom Information",
  anchor,
  content: room.metadata
});

const answer = await SpatialOS.ai.ask({
  question: "What is happening in this classroom?",
  context: {
    entity: room
  }
});
This is illustrative API design, not an existing working SDK.

The important goal is that the application developer uses SpatialOS capabilities rather than directly integrating every sensor, database, AI model and XR runtime.
8. What should you build first?
This is where I would be careful.

You are not trying to build all 12 subsystems immediately. You're trying to establish a working foundation that can grow into them.

I would develop SpatialOS in six phases.
1. Phase 1 — SpatialOS Core
   Start here
   Build the foundational software.
   - Application shell.
   - User and workspace management.
   - Spatial entity model.
   - World and coordinate system.
   - Spatial database.
   - Basic 3D scene viewer.
   - Internal event system.
   Deliverable: a desktop application where you can create a virtual environment, add spatial objects and save their positions and relationships.
2. Phase 2 — Spatial Runtime
   
   Add real-world spatial awareness.
   - Camera integration.
   - Plane detection.
   - Device tracking.
   - Spatial anchors.
   - Object placement.
   - Anchor persistence.
   - Basic environmental understanding.
   Deliverable: open SpatialOS on a supported Android phone, recognise a surface, place a digital object and restore its position.
3. Phase 3 — Spatial Experience
   
   Create the actual SpatialOS interface.
   - Spatial home environment.
   - Floating windows.
   - 2D and 3D panels.
   - Application launcher.
   - Spatial navigation.
   - Workspace persistence.
   - Multiple application windows.
   Deliverable: a usable spatial workspace rather than an ordinary AR demonstration.
4. Phase 4 — Contextual AI
   
   Connect your AI system to the spatial environment.
   - Object-aware AI.
   - Context retrieval.
   - Document and knowledge search.
   - Voice interaction.
   - Spatial memory.
   - Application tools.
   - Permission-based actions.
   Deliverable: an assistant that understands the user's current spatial environment and can answer questions about its contents.
5. Phase 5 — Application Framework
   
   Build reusable applications on top of the platform.
   - Application SDK.
   - Developer APIs.
   - App lifecycle.
   - Plugin system.
   - Application permissions.
   - Content management.
   - Cross-device compatibility.
   Deliverable: independent applications using the same SpatialOS services.
6. Phase 6 — Cross-device SpatialOS
   
   Expand the platform.
   - Android.
   - Desktop.
   - VR.
   - AR/MR.
   - Browser.
   - Shared spatial environments.
   - Multi-user synchronisation.
   Deliverable: the same spatial world and applications working across supported device types.
9. What I recommend for your actual development environment
Given your Acer laptop's Ryzen 5 5625U, 8 GB RAM and no dedicated GPU, I would use a lightweight, web-first development approach.
Initial development setup
Laptop — main development environment
- VS Code
- React + TypeScript
- Three.js
- Python FastAPI
- SQLite
- Git
- PostgreSQL later
Android phone — spatial testing
- Android Studio
- Kotlin
- ARCore
- Camera and sensor testing
- Spatial anchor experiments
AI development
- Python
- Model abstraction layer
- Lightweight local model experiments
- Embedding and retrieval pipeline
- Optional cloud inference
I would not start with a large Unity project, a custom Android ROM, a custom Linux distribution or your own SLAM implementation. Those would consume a lot of time before the underlying platform architecture is established.

You can introduce Unity or Godot when a particular advanced application genuinely needs them.
10. The most important architectural decisions
There are several decisions I would establish before substantial coding.
Decision	My recommendation
Operating system	Build above existing OS initially
Architecture	Modular platform with well-defined services
Spatial representation	Entity graph + coordinate frames
Spatial tracking	Device-native runtimes
Rendering	Pluggable rendering backend
3D assets	glTF/GLB initially
Complex scenes	OpenUSD interoperability
AI	Model-independent context engine
Data	Local-first, synchronisable
Applications	Independent apps using a shared SDK
Hardware support	Device abstraction layer
Security	Permission-based access to spatial data
One more important decision: keep the spatial world model independent from its visual presentation.

A classroom exists as a spatial entity whether the user views it on a phone, in a VR headset, on a desktop map or through an AR interface.

That separation is essential to making SpatialOS generic.
11. Technical resources worth studying
These are good starting points for understanding the existing foundations rather than reinventing them.
OpenXR — XR device abstraction
Official OpenXR documentationLearn how applications communicate with XR runtimes.
ARCore — spatial understanding
ARCore developer documentationStudy tracking, anchors, planes, depth and environmental understanding.
WebXR — browser-based immersive computing
WebXR specificationUnderstand how browsers access immersive devices and XR sessions.
OpenUSD — 3D scene representation
OpenUSD documentationStudy scene composition, hierarchies, relationships and reusable 3D data.
Three.js — 3D rendering
Three.js documentationBuild the first SpatialOS 3D environment.
12. My final recommendation: establish the SpatialOS Core specification first
Before writing thousands of lines of code, create a technical specification defining:
1. What constitutes a spatial world?
2. How are spatial entities represented?
3. How are coordinate frames and anchors managed?
4. How does an application access the world?
5. How does AI receive spatial context?
6. How do applications share data?
7. How is spatial data synchronised between devices?
8. How are permissions and privacy enforced?
9. How does the same application adapt to different devices?
10. How can developers extend the platform?
This specification will become your architectural reference as the project grows.

The first milestone I would set is quite specific:
First engineering milestone
SpatialOS Core v0.1
A working spatial desktop environment with:
- A persistent 3D world.
- A spatial entity and relationship database.
- Movable and resizable panels.
- A basic 3D model viewer.
- An application/plugin interface.
- A contextual AI assistant.
- A clean API between all these components.
Then add Android AR as the first real-world spatial interface.
One thing I particularly want to emphasise: don't make SpatialOS an application that happens to contain AR, VR and AI. Make it a platform whose underlying spatial model, services and application interfaces make those capabilities available to any application.

That is the difference between developing one impressive XR project and developing an actual spatial computing platform.