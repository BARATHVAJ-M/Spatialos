Understood. Let's reduce the scope significantly.

You're building a working XR prototype, not a complete educational platform.

For Prototype 1, you need just:
- One 3D model.
- One real-world placement experience.
- One Disassemble button.
- One Function button.
- Three interactive mechanical components/functions.
No automatic component recognition, no AI, no complex learning system, no multiple model library.
1. Your first prototype: Interactive Engine XR
I recommend using a single-cylinder four-stroke engine.






















8











Why this model?

Because it gives you three understandable mechanical movements:
Component	What the user sees
Piston	Moves up and down
Connecting rod	Moves between piston and crankshaft
Crankshaft	Rotates

You can demonstrate all three with one engine model.
2. Exact app experience
SpatialOS Engine Explorer








loncinindustries.com


Engine Model
Loaded

Disassemble

Separate engine parts


Function

Show engine movement



Concept interface, not a live engine simulator.

The user journey:
1. Open SpatialOS.
2. Open Engine Explorer.
3. Select the engine model from Downloads.
4. Place it on a real-world surface.
5. Rotate and resize using hand gestures.
6. Press Disassemble to separate its components.
7. Press Function to see the mechanical movements.
8. Press Reset to restore the original model.
3. How to build this properly on a mobile XR headset
I recommend Unity + Android as your main development platform.

You don't need to build a separate Android application and then another VR application. Build one Unity Android application that handles model loading, rendering, interactions and XR display.

There are three separate systems to develop:
1. Model system – loads and animates the engine.
2. XR system – displays it in the headset and places it in the environment.
3. Interaction system – hand gestures and the two buttons.
3.1 The 3D model preparation
This is the most important part.

Your engine model must have separate components, not one combined object.








ict.com.cn


Prepare the model in Blender:
Engine
├── Cylinder
├── Piston
├── Connecting_Rod
├── Crankshaft
├── Flywheel
└── Engine_Body


Each component must have:
- Its own mesh.
- Correct pivot point.
- Correct initial position.
- Correct rotation axis.
- A meaningful name.
Export it as a .glb file.

Important: You only need to prepare this model once. You don't need automatic disassembly for the prototype.
3.2 Build the XR display and real-world placement
Here is where you need to make an important technical choice.

There are two different rendering approaches:
Approach A — Normal mobile AR first








applighter.com


- Rear camera displays the real world.
- ARCore tracks the phone's position.
- Detects horizontal surfaces.
- Places the engine on the detected surface.
- User sees the model directly on the phone screen.
Easiest starting point

Approach B — Mobile VR headset with passthrough








vodafone.de


- Phone screen renders left and right eye views.
- Rear camera supplies the real-world video.
- Tracking estimates the headset position.
- The engine is rendered over the camera view.
- Hand interaction controls the model.
More technically difficult

The catch: Google Cardboard provides mobile VR stereo rendering and head rotation, while AR Foundation with ARCore provides camera passthrough, plane detection and world tracking. They are not simply two plugins you can enable together: Unity uses one XR loader at a time. A custom stereo rendering approach using ARCore tracking is possible, but is more advanced. 
Google for Developers+2


My recommendation: Build and validate the real-world placement using ARCore first, then develop the headset stereo rendering around that tracking system. Don't build two separate model applications.
3.3 Model placement
Your placement system should work like this:
1. Camera starts.
2. Detect a flat surface.
3. Show a placement indicator.
4. User pinches or taps to place the engine.
5. Create an anchor.
6. Attach the engine to the anchor.
7. Allow repositioning and scaling.
Unity AR Foundation provides plane detection and anchors through its ARCore integration. 
4.0.12+1

4. How the two buttons should work
This is the actual functionality I would implement.
Button 1: Disassemble








grabcad.com


When the user presses Disassemble:
- Piston moves upwards.
- Cylinder moves slightly upwards.
- Connecting rod moves away from the engine.
- Crankshaft moves downwards.
- Each component becomes visually distinguishable.
When pressed again, the parts return to their original positions.

You can achieve this with simple Unity Transform animations. You don't need a real physics-based disassembly engine.
Button 2: Function








mozaweb.com


When the user presses Function:
- Piston moves up and down.
- Connecting rod follows the piston.
- Crankshaft rotates.
- The movement repeats continuously.
This is a coordinated animation, not a real combustion simulation.

For your first model, you can use a mathematically calculated crankshaft-piston mechanism so that the connecting rod moves correctly with the crankshaft.
Button 3: Reset
Return the engine to its original assembled position and stop all animations.
5. How to implement these features in Unity
Your model should be structured like this:
EngineRoot
│
├── EngineBody
│
├── Cylinder
│
├── Piston
│
├── ConnectingRod
│
└── Crankshaft


Create three scripts:
Script	Responsibility
ModelController.cs	Load, display and manage model
DisassemblyController.cs	Separate and restore components
FunctionController.cs	Animate piston, rod and crankshaft

Your interaction system will call these functions:
Disassemble();
Reassemble();
StartFunction();
StopFunction();
ResetModel();


The important part is saving the original positions and rotations of each component when the model loads. All animations should work relative to those saved transforms.
6. How to load the model from mobile Downloads
For this, use Android's Storage Access Framework.

The workflow:
Android Downloads

engine.glb


Android File Picker

User selects the model


Unity Model Importer

glTFast loads GLB and its hierarchy


SpatialOS Learning Studio

Model displayed in XR


Use:
- Android native file picker (ACTION_OPEN_DOCUMENT).
- Unity Android bridge to receive the selected file.
- glTFast for runtime GLB loading.
- Unity GameObjects for component manipulation.
glTFast supports runtime loading of GLB files and instantiating their scenes. 
GitHub+1


For the first prototype, accept only self-contained .glb models. This avoids handling missing textures and external model dependencies.
7. Complete development stack
SpatialOS Learning Studio – Technology Stack










Unity

Main application and 3D rendering













AR Foundation + ARCore

Camera, surface detection and world anchors













MediaPipe Hand Landmarker

Hand landmarks and pinch detection













Blender

Prepare engine model and component pivots













Android

Mobile deployment and file access



8. Your actual MVP scope
I would freeze the first release to this:
SpatialOS Engine Explorer v0.1
Prototype









mergeedu.blog


Feature	Included
Import one GLB model	Yes
Real-world placement	Yes
Hand-based movement	Yes
Rotate and resize	Yes
Disassemble	Yes
Reassemble	Yes
Functional animation	Yes
Component labels	Yes
Multiple models	No
AI identification	No
Multiplayer	No
Automatic simulation	No


9. The order I want you to follow
Don't start with hand tracking or camera passthrough immediately.
1. Create the engine model in Blender.
2. Make sure all components are separate.
3. Load the GLB into Unity.
4. Implement Disassemble, Function and Reset.
5. Test the animations on your Android phone.
6. Implement ARCore placement.
7. Add hand tracking.
8. Integrate stereo headset rendering and test the camera passthrough.
This order prevents you from debugging the model, animations, hand tracking and XR hardware simultaneously.

One hardware check before we begin
There is one thing I want to establish because it changes the entire XR implementation.

Are you planning to use your Realme Narzo 50 (Helio G96) for this prototype, or a different Android phone?

The reason is that ARCore device support, camera access, graphics performance and thermal limitations must be checked on the actual phone before choosing the final headset architecture.

You can also refer to the official development guides:
- Google Cardboard – Unity VR setup
- Google ARCore – Unity setup
- Unity glTFast – 3D model loading
My recommendation is to make the engine animation work first. Once you can load the engine, disassemble it and animate its three moving parts smoothly, you have the foundation of your first SpatialOS educational application.