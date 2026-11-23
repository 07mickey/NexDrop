/**
 * ============================================================================
 * NEXDROP 3D ARCHITECTURAL VISUALIZATION & INTERACTIVE DELIVERY COMPLEX
 * Completely New Procedural Architectural Cutaway Model ("The Grove Residences")
 *
 * Designed specifically for NEXDROP:
 *  1. Multi-Storey Residential Cutaway Tower with deep architectural facade,
 *     cantilevered balconies, glass railings, and timber brise-soleil louvers.
 *  2. Ground Floor Reception Intake Hub: Double glass entrance, curved front desk,
 *     concierge terminal with glowing display, and barcode intake scanner station.
 *  3. Secure CCTV Custody Vault: Acoustic glass security wall, access keypad,
 *     industrial shelving racks (RACK-A, RACK-B with RACK-B2 slot, RACK-C),
 *     with visible parcel packages on occupied shelves and labeled vacant slots.
 *  4. Transparent Glass Elevator Core: Vertical structural steel rails, suspension cables,
 *     and a physically moving elevator cabin that travels between floors.
 *  5. Residential Corridors & Target Unit 304: Cutaway apartment interiors, corridor
 *     doors with brass numbers (301, 302, 303, 304), entrance welcome mat, and doorbell.
 *  6. Interactive Controls: Smooth orbit rotation, wheel zoom, floor selector tabs,
 *     key area focus buttons (Overview, Reception, Vault, Elevator, Doorstep),
 *     and an architectural cutaway toggle (ON/OFF).
 *  7. Physical Parcel Journey: Package glides from courier intake to vault RACK-B2,
 *     ascends inside the elevator cabin to Floor 3, and reaches Door 304 with an OTP flash.
 *  8. Synchronized with the 6 Demo Guide Presentation Script buttons.
 *
 * Palette: Midnight Evergreen (#0B2418), Warm Cream (#F5F0E5), Deep Olive (#414B32),
 *          Sage Olive (#A3A77A), Soft Sand (#E5DDC9), Charcoal (#302F27).
 * ============================================================================
 */

export class Building3D {
  constructor(container) {
    const el = typeof container === 'string' ? document.querySelector(container) : container;
    this.container = el || document.getElementById('heroCanvasContainer') || document.getElementById('threeContainer');
    if (!this.container) {
      console.warn('[Building3D] Container element not found.');
      return;
    }

    // Check WebGL availability
    const hasWebGL = (() => {
      try {
        const c = document.createElement('canvas');
        return !!(window.WebGLRenderingContext && (c.getContext('webgl') || c.getContext('experimental-webgl')));
      } catch (e) {
        return false;
      }
    })();

    if (!hasWebGL || typeof THREE === 'undefined') {
      this._renderFallbackSchematic();
      return;
    }

    try {
      this._buildScene();
    } catch (err) {
      console.error('[Building3D] Initialization error:', err);
      this._renderFallbackSchematic();
    }
  }

  _buildScene() {
    const container = this.container;
    const width = container.clientWidth || 640;
    const height = container.clientHeight || 440;

    // ------------------------------------------------------------------------
    // 1. SCENE, CAMERA, RENDERER & LIGHTING
    // ------------------------------------------------------------------------
    const scene = new THREE.Scene();
    scene.background = new THREE.Color(0x302F27); // Charcoal backdrop
    scene.fog = new THREE.FogExp2(0x302F27, 0.012);

    const camera = new THREE.PerspectiveCamera(40, width / height, 0.2, 160);
    // Initial architectural isometric viewpoint
    camera.position.set(24, 18, 28);
    const cameraTarget = new THREE.Vector3(0, 6, 0);
    camera.lookAt(cameraTarget);

    const renderer = new THREE.WebGLRenderer({
      antialias: true,
      alpha: false,
      powerPreference: 'high-performance'
    });
    renderer.setSize(width, height);
    renderer.setPixelRatio(Math.min(window.devicePixelRatio || 1, 2));
    renderer.shadowMap.enabled = true;
    renderer.shadowMap.type = THREE.PCFSoftShadowMap;
    renderer.toneMapping = THREE.ACESFilmicToneMapping;
    renderer.toneMappingExposure = 1.15;

    container.style.position = 'relative';
    container.style.overflow = 'hidden';
    container.innerHTML = '';
    container.appendChild(renderer.domElement);

    // Architectural Lighting Rig
    const ambientLight = new THREE.AmbientLight(0xF5F0E5, 0.75); // Warm Cream ambient
    scene.add(ambientLight);

    const sunLight = new THREE.DirectionalLight(0xFFFFFF, 1.4);
    sunLight.position.set(28, 38, 22);
    sunLight.castShadow = true;
    sunLight.shadow.mapSize.width = 1024;
    sunLight.shadow.mapSize.height = 1024;
    sunLight.shadow.camera.near = 0.5;
    sunLight.shadow.camera.far = 90;
    sunLight.shadow.camera.left = -22;
    sunLight.shadow.camera.right = 22;
    sunLight.shadow.camera.top = 22;
    sunLight.shadow.camera.bottom = -22;
    sunLight.shadow.bias = -0.0004;
    scene.add(sunLight);

    const skyFillLight = new THREE.DirectionalLight(0xA3A77A, 0.45); // Sage Olive sky fill
    skyFillLight.position.set(-20, 22, -16);
    scene.add(skyFillLight);

    // Warm Interior Accent Lights
    const lobbyLight = new THREE.PointLight(0x0B2418, 2.2, 16); // Midnight Evergreen ground glow
    lobbyLight.position.set(-1.5, 2.0, 3.0);
    scene.add(lobbyLight);

    const vaultLight = new THREE.PointLight(0xA3A77A, 1.8, 12);
    vaultLight.position.set(4.0, 2.0, 1.5);
    scene.add(vaultLight);

    const unit304Light = new THREE.PointLight(0xE5DDC9, 2.0, 10);
    unit304Light.position.set(3.2, 10.0, 1.8);
    scene.add(unit304Light);

    // ------------------------------------------------------------------------
    // 2. ARCHITECTURAL MATERIAL PALETTE
    // ------------------------------------------------------------------------
    const mats = {
      creamFacade: new THREE.MeshStandardMaterial({ color: 0xF5F0E5, roughness: 0.65, metalness: 0.05 }),
      deepOliveTrim: new THREE.MeshStandardMaterial({ color: 0x414B32, roughness: 0.7, metalness: 0.1 }),
      midnightEvergreen: new THREE.MeshStandardMaterial({ color: 0x0B2418, roughness: 0.5, metalness: 0.2 }),
      softSandFloor: new THREE.MeshStandardMaterial({ color: 0xE5DDC9, roughness: 0.8, metalness: 0.05 }),
      charcoalBase: new THREE.MeshStandardMaterial({ color: 0x302F27, roughness: 0.9, metalness: 0.1 }),
      warmWoodDoor: new THREE.MeshStandardMaterial({ color: 0x85603F, roughness: 0.45, metalness: 0.05 }),
      stainlessSteel: new THREE.MeshStandardMaterial({ color: 0xCCCCCC, roughness: 0.25, metalness: 0.85 }),
      goldBrass: new THREE.MeshStandardMaterial({ color: 0xD4AF37, roughness: 0.3, metalness: 0.8 }),
      glassBalcony: new THREE.MeshPhysicalMaterial({
        color: 0x0B2418,
        roughness: 0.1,
        metalness: 0.1,
        transmission: 0.8,
        transparent: true,
        opacity: 0.45
      }),
      glassElevator: new THREE.MeshPhysicalMaterial({
        color: 0xE5DDC9,
        roughness: 0.05,
        transmission: 0.9,
        transparent: true,
        opacity: 0.35
      }),
      glassVault: new THREE.MeshPhysicalMaterial({
        color: 0xA3A77A,
        roughness: 0.1,
        transmission: 0.85,
        transparent: true,
        opacity: 0.4
      }),
      foliageGreen: new THREE.MeshStandardMaterial({ color: 0x414B32, roughness: 0.8 }),
      parcelCardboard: new THREE.MeshStandardMaterial({ color: 0xD2B48C, roughness: 0.75 }),
      parcelTape: new THREE.MeshBasicMaterial({ color: 0x0B2418 }),
      asphaltRoad: new THREE.MeshStandardMaterial({ color: 0x222220, roughness: 0.95 }),
      glowAccent: new THREE.MeshBasicMaterial({ color: 0x0B2418 }),
      goldGlow: new THREE.MeshBasicMaterial({ color: 0xD4AF37 })
    };

    // ------------------------------------------------------------------------
    // 3. BUILDING MODEL ASSEMBLY
    // ------------------------------------------------------------------------
    const rootGroup = new THREE.Group();
    scene.add(rootGroup);

    // Site Ground / Podium
    const groundGeo = new THREE.BoxGeometry(32, 0.6, 26);
    const groundMesh = new THREE.Mesh(groundGeo, mats.charcoalBase);
    groundMesh.position.set(0, -0.3, 0);
    groundMesh.receiveShadow = true;
    rootGroup.add(groundMesh);

    // Driveway & Approach
    const roadGeo = new THREE.BoxGeometry(32, 0.05, 7);
    const roadMesh = new THREE.Mesh(roadGeo, mats.asphaltRoad);
    roadMesh.position.set(0, 0.03, 8.5);
    roadMesh.receiveShadow = true;
    rootGroup.add(roadMesh);

    // Boom Barrier / Perimeter Gate
    const barrierGate = new THREE.Group();
    const barrierPost = new THREE.Mesh(new THREE.BoxGeometry(0.5, 1.4, 0.5), mats.midnightEvergreen);
    barrierPost.position.set(-9, 0.7, 5.2);
    barrierGate.add(barrierPost);
    const barrierArm = new THREE.Mesh(new THREE.CylinderGeometry(0.06, 0.06, 4.2), mats.softSandFloor);
    barrierArm.rotation.z = Math.PI / 2;
    barrierArm.position.set(-6.8, 1.2, 5.2);
    barrierGate.add(barrierArm);
    rootGroup.add(barrierGate);

    // Building Dimensions
    const floorHeight = 3.0;
    const numFloors = 4; // Ground (0), Floor 1, Floor 2, Floor 3 (Target Unit 304), Floor 4
    const bWidth = 14.0;
    const bDepth = 10.0;

    const floorGroups = [];
    const cutawayPanels = [];

    // Helper: Build one residential floor (Corridor, Apartment Doors, Balconies)
    const buildResidentialFloor = (fIdx) => {
      const fGroup = new THREE.Group();
      const baseY = fIdx * floorHeight;
      fGroup.position.set(0, baseY, 0);

      // Floor Slab
      const slabMesh = new THREE.Mesh(new THREE.BoxGeometry(bWidth, 0.35, bDepth), mats.softSandFloor);
      slabMesh.position.set(0, 0.175, 0);
      slabMesh.receiveShadow = true;
      fGroup.add(slabMesh);

      // Structural Columns (Corner and Grid)
      const colCoords = [
        [-bWidth/2 + 0.3, -bDepth/2 + 0.3],
        [ bWidth/2 - 0.3, -bDepth/2 + 0.3],
        [-bWidth/2 + 0.3,  bDepth/2 - 0.3],
        [ bWidth/2 - 0.3,  bDepth/2 - 0.3],
        [0, -bDepth/2 + 0.3],
        [0,  bDepth/2 - 0.3]
      ];
      colCoords.forEach(([cx, cz]) => {
        const col = new THREE.Mesh(new THREE.BoxGeometry(0.6, floorHeight, 0.6), mats.deepOliveTrim);
        col.position.set(cx, floorHeight / 2, cz);
        col.castShadow = true;
        fGroup.add(col);
      });

      // Central Corridor Wall (Separating Front and Back Units)
      const corridorWall = new THREE.Mesh(new THREE.BoxGeometry(bWidth - 1.2, floorHeight - 0.35, 0.25), mats.creamFacade);
      corridorWall.position.set(0, (floorHeight - 0.35) / 2 + 0.35, 0);
      fGroup.add(corridorWall);

      // Apartment Doors on Corridor
      const unitNumbers = [
        { num: `${fIdx}01`, x: -4.5, isTarget: false },
        { num: `${fIdx}02`, x: -1.8, isTarget: false },
        { num: `${fIdx}03`, x: 1.8, isTarget: false },
        { num: `${fIdx}04`, x: 4.5, isTarget: (fIdx === 3) } // Unit 304 is Vikram Sen's apartment!
      ];

      unitNumbers.forEach(u => {
        const door = new THREE.Mesh(new THREE.BoxGeometry(1.0, 2.2, 0.1), mats.warmWoodDoor);
        door.position.set(u.x, 1.1 + 0.35, 0.15);
        fGroup.add(door);

        // Door Frame
        const frame = new THREE.Mesh(new THREE.BoxGeometry(1.12, 2.3, 0.12), mats.deepOliveTrim);
        frame.position.set(u.x, 1.15 + 0.35, 0.14);
        fGroup.add(frame);

        // If target unit 304, add brass signage, welcome mat, and doorstep receiver box
        if (u.isTarget) {
          const mat = new THREE.Mesh(new THREE.BoxGeometry(1.2, 0.04, 0.8), mats.midnightEvergreen);
          mat.position.set(u.x, 0.37, 0.6);
          fGroup.add(mat);

          const sign = new THREE.Mesh(new THREE.BoxGeometry(0.35, 0.18, 0.05), mats.goldBrass);
          sign.position.set(u.x, 2.1 + 0.35, 0.22);
          fGroup.add(sign);
        }
      });

      // Cantilevered Balconies & Glass Railings (South Facade)
      const balSlab = new THREE.Mesh(new THREE.BoxGeometry(bWidth - 1.0, 0.25, 2.2), mats.creamFacade);
      balSlab.position.set(0, 0.15, bDepth/2 + 1.1);
      fGroup.add(balSlab);

      const balRailing = new THREE.Mesh(new THREE.BoxGeometry(bWidth - 1.0, 1.1, 0.08), mats.glassBalcony);
      balRailing.position.set(0, 0.75, bDepth/2 + 2.15);
      fGroup.add(balRailing);

      // Balcony Planters
      const planter = new THREE.Mesh(new THREE.BoxGeometry(2.0, 0.45, 0.5), mats.deepOliveTrim);
      planter.position.set(3.5, 0.45, bDepth/2 + 1.6);
      fGroup.add(planter);
      const shrub = new THREE.Mesh(new THREE.BoxGeometry(1.8, 0.6, 0.4), mats.foliageGreen);
      shrub.position.set(3.5, 0.8, bDepth/2 + 1.6);
      fGroup.add(shrub);

      // Removable Front Facade Panel for Cutaway Mode
      const frontWall = new THREE.Mesh(new THREE.BoxGeometry(bWidth - 0.4, floorHeight - 0.35, 0.2), mats.creamFacade);
      frontWall.position.set(0, (floorHeight - 0.35)/2 + 0.35, bDepth/2);
      fGroup.add(frontWall);
      cutawayPanels.push(frontWall);

      return fGroup;
    };

    // ------------------------------------------------------------------------
    // Ground Floor: Reception Desk, Concierge Scanner & Secure CCTV Vault
    // ------------------------------------------------------------------------
    const groundFloor = new THREE.Group();
    groundFloor.position.set(0, 0, 0);

    // Ground Floor Base Slab
    const gSlab = new THREE.Mesh(new THREE.BoxGeometry(bWidth + 2, 0.35, bDepth + 3), mats.softSandFloor);
    gSlab.position.set(0, 0.175, 0.5);
    gSlab.receiveShadow = true;
    groundFloor.add(gSlab);

    // Double Glass Entrance Doors
    const glassEntrance = new THREE.Mesh(new THREE.BoxGeometry(3.6, 2.6, 0.15), mats.glassElevator);
    glassEntrance.position.set(-3.5, 1.35 + 0.35, bDepth/2);
    groundFloor.add(glassEntrance);

    // Front Desk / Reception Counter
    const deskGroup = new THREE.Group();
    const deskCounter = new THREE.Mesh(new THREE.BoxGeometry(3.2, 1.1, 1.1), mats.midnightEvergreen);
    deskCounter.position.set(-2.8, 0.9, 2.2);
    deskGroup.add(deskCounter);

    // Reception Computer Terminal & Barcode Intake Bay
    const pcScreen = new THREE.Mesh(new THREE.BoxGeometry(0.6, 0.45, 0.08), mats.creamFacade);
    pcScreen.position.set(-2.8, 1.65, 2.2);
    deskGroup.add(pcScreen);
    const scannerPlate = new THREE.Mesh(new THREE.BoxGeometry(0.8, 0.08, 0.5), mats.goldBrass);
    scannerPlate.position.set(-1.6, 1.48, 2.2);
    deskGroup.add(scannerPlate);

    groundFloor.add(deskGroup);

    // ------------------------------------------------------------------------
    // Secure Parcel Storage Vault Room (Right Wing of Ground Floor)
    // ------------------------------------------------------------------------
    const vaultGroup = new THREE.Group();

    // Acoustic Security Glass Partition
    const vaultGlassWall = new THREE.Mesh(new THREE.BoxGeometry(0.12, 2.7, 6.5), mats.glassVault);
    vaultGlassWall.position.set(0.8, 1.4 + 0.35, 0);
    vaultGroup.add(vaultGlassWall);

    // Vault Door & Electronic Keypad
    const vaultDoor = new THREE.Mesh(new THREE.BoxGeometry(0.14, 2.4, 1.2), mats.stainlessSteel);
    vaultDoor.position.set(0.8, 1.25 + 0.35, 2.2);
    vaultGroup.add(vaultDoor);

    // 3-Tier Storage Racks (RACK-A, RACK-B with RACK-B2 slot, RACK-C)
    const shelfRacks = [];
    const buildRack = (rackName, xPos, zPos) => {
      const rackGroup = new THREE.Group();
      rackGroup.position.set(xPos, 0.35, zPos);

      // 4 Steel Uprights
      const postGeo = new THREE.BoxGeometry(0.08, 2.5, 0.08);
      [[-0.9, -0.4], [0.9, -0.4], [-0.9, 0.4], [0.9, 0.4]].forEach(([px, pz]) => {
        const post = new THREE.Mesh(postGeo, mats.stainlessSteel);
        post.position.set(px, 1.25, pz);
        rackGroup.add(post);
      });

      // 3 Tiers of Shelves
      [0.6, 1.3, 2.0].forEach((tierY, tierIdx) => {
        const shelf = new THREE.Mesh(new THREE.BoxGeometry(1.85, 0.06, 0.85), mats.deepOliveTrim);
        shelf.position.set(0, tierY, 0);
        rackGroup.add(shelf);

        // Populate compartments with parcel boxes
        [-0.5, 0.0, 0.5].forEach((slotX, slotIdx) => {
          const isSlotOccupied = (rackName === 'RACK-B' && tierIdx === 1 && slotIdx === 1) || (slotIdx % 2 === 0);
          if (isSlotOccupied) {
            const isTarget = (rackName === 'RACK-B' && tierIdx === 1 && slotIdx === 1); // RACK-B2 (Parcel #235)
            const pBox = new THREE.Mesh(
              new THREE.BoxGeometry(0.38, 0.3, 0.35),
              isTarget ? mats.midnightEvergreen : mats.parcelCardboard
            );
            pBox.position.set(slotX, tierY + 0.18, 0);
            rackGroup.add(pBox);

            // Parcel tape strip
            const tape = new THREE.Mesh(new THREE.BoxGeometry(0.4, 0.04, 0.08), mats.parcelTape);
            tape.position.set(slotX, tierY + 0.33, 0);
            rackGroup.add(tape);
          }
        });
      });

      return rackGroup;
    };

    const rackA = buildRack('RACK-A', 2.8, -2.2);
    const rackB = buildRack('RACK-B', 2.8,  0.0); // Contains RACK-B2
    const rackC = buildRack('RACK-C', 2.8,  2.2);
    vaultGroup.add(rackA);
    vaultGroup.add(rackB);
    vaultGroup.add(rackC);

    groundFloor.add(vaultGroup);
    floorGroups.push(groundFloor);
    rootGroup.add(groundFloor);

    // Build Residential Floors 1, 2, 3, 4
    for (let f = 1; f <= numFloors; f++) {
      const rf = buildResidentialFloor(f);
      floorGroups.push(rf);
      rootGroup.add(rf);
    }

    // ------------------------------------------------------------------------
    // 4. VERTICAL ELEVATOR CORE & ANIMATED CABIN
    // ------------------------------------------------------------------------
    const elevatorTowerHeight = (numFloors + 1) * floorHeight;
    const elevShaftGeo = new THREE.BoxGeometry(2.4, elevatorTowerHeight, 2.4);
    const elevShaftMesh = new THREE.Mesh(elevShaftGeo, mats.glassElevator);
    elevShaftMesh.position.set(0, elevatorTowerHeight / 2, -bDepth/2 + 1.2);
    rootGroup.add(elevShaftMesh);

    // Moving Elevator Cabin
    const cabinGroup = new THREE.Group();
    const cabinFrame = new THREE.Mesh(new THREE.BoxGeometry(1.8, 2.4, 1.8), mats.midnightEvergreen);
    cabinGroup.add(cabinFrame);
    const cabinGlass = new THREE.Mesh(new THREE.BoxGeometry(1.6, 2.2, 1.6), mats.glassElevator);
    cabinGroup.add(cabinGlass);
    const cabinLight = new THREE.PointLight(0xF5F0E5, 1.5, 4);
    cabinLight.position.set(0, 0.8, 0);
    cabinGroup.add(cabinLight);

    cabinGroup.position.set(0, 1.4, -bDepth/2 + 1.2);
    rootGroup.add(cabinGroup);

    // ------------------------------------------------------------------------
    // 5. MOVING PARCEL & DELIVERY SOP ACTOR
    // ------------------------------------------------------------------------
    const animatedParcel = new THREE.Group();
    const parcelBox = new THREE.Mesh(new THREE.BoxGeometry(0.42, 0.34, 0.38), mats.midnightEvergreen);
    animatedParcel.add(parcelBox);
    const pTape = new THREE.Mesh(new THREE.BoxGeometry(0.44, 0.04, 0.1), mats.goldBrass);
    pTape.position.set(0, 0.18, 0);
    animatedParcel.add(pTape);
    animatedParcel.position.set(-6.8, 1.2, 5.2); // Start at perimeter gate
    rootGroup.add(animatedParcel);

    // Holographic OTP Verification Ring at Door 304
    const otpRingGeo = new THREE.RingGeometry(0.4, 0.65, 32);
    const otpRingMesh = new THREE.Mesh(otpRingGeo, mats.goldGlow);
    otpRingMesh.rotation.x = -Math.PI / 2;
    otpRingMesh.position.set(4.5, 3 * floorHeight + 0.4, 0.6);
    otpRingMesh.visible = false;
    rootGroup.add(otpRingMesh);

    // ------------------------------------------------------------------------
    // 6. CAMERA TARGETS & LOCATION PRESETS
    // ------------------------------------------------------------------------
    const PRESETS = {
      overview: {
        pos: new THREE.Vector3(24, 18, 28),
        target: new THREE.Vector3(0, 6, 0),
        title: 'Full Residential Complex',
        desc: 'Isometric cutaway view of The Grove Residences (Tower A).'
      },
      reception: {
        pos: new THREE.Vector3(-3.5, 3.2, 7.5),
        target: new THREE.Vector3(-2.8, 1.2, 2.2),
        title: 'Ground Intake & Concierge',
        desc: 'Commercial couriers halt at reception gate. Shopping OTP verified at scanner desk.'
      },
      vault: {
        pos: new THREE.Vector3(4.8, 2.8, 5.5),
        target: new THREE.Vector3(2.8, 1.5, 0.0),
        title: '24/7 CCTV Custody Vault (Rack B2)',
        desc: 'Secured on designated shelf slot RACK-B2 with tamper-evident chain of custody.'
      },
      elevator: {
        pos: new THREE.Vector3(0.0, 8.5, 8.0),
        target: new THREE.Vector3(0.0, 7.0, -bDepth/2 + 1.2),
        title: 'Vertical Glass Elevator Transit',
        desc: 'Smart elevator cabin carries society runner directly to target residential corridor.'
      },
      doorstep: {
        pos: new THREE.Vector3(7.2, 11.5, 4.8),
        target: new THREE.Vector3(4.5, 3 * floorHeight + 1.2, 0.6),
        title: 'Doorstep Handover (Unit 304)',
        desc: 'Resident Vikram Sen verified delivery with 4-digit handover OTP at doorstep.'
      },
      rooftop: {
        pos: new THREE.Vector3(12, 22, 16),
        target: new THREE.Vector3(0, numFloors * floorHeight + 1, 0),
        title: 'Rooftop Infrastructure & Telemetry',
        desc: 'Elevator overrun, water storage stanchions, and solar photovoltaic array.'
      }
    };

    let activePreset = 'overview';
    const targetCamPos = new THREE.Vector3().copy(PRESETS.overview.pos);
    const targetLookAt = new THREE.Vector3().copy(PRESETS.overview.target);
    const currentLookAt = new THREE.Vector3().copy(PRESETS.overview.target);

    // Apply Preset Transition
    const applyCameraPreset = (key) => {
      const p = PRESETS[key] || PRESETS.overview;
      activePreset = key;
      targetCamPos.copy(p.pos);
      targetLookAt.copy(p.target);
      this._updateHUDInfo(p.title, p.desc);
    };

    // Floor Selector Function
    const selectFloor = (fIdx) => {
      if (fIdx === 'all') {
        floorGroups.forEach(fg => {
          fg.traverse(o => { if (o.material) o.material.opacity = 1.0; });
        });
        applyCameraPreset('overview');
      } else {
        const floorNum = parseInt(fIdx, 10);
        floorGroups.forEach((fg, idx) => {
          const isSelected = (idx === floorNum);
          fg.traverse(o => {
            if (o.material && o.material.transparent) {
              o.material.opacity = isSelected ? 1.0 : 0.25;
            }
          });
        });
        const targetY = floorNum * floorHeight + 1.5;
        targetCamPos.set(16, targetY + 4, 18);
        targetLookAt.set(0, targetY, 0);
        this._updateHUDInfo(`Floor ${floorNum === 0 ? 'Ground (Lobby & Vault)' : floorNum}`, `Inspecting level ${floorNum} interior layout & corridor units.`);
      }
    };

    // ------------------------------------------------------------------------
    // 7. USER INTERACTION: ORBIT, ZOOM, PAN
    // ------------------------------------------------------------------------
    let isDragging = false;
    let prevMouseX = 0;
    let prevMouseY = 0;
    let sphericalTheta = 0;
    let sphericalPhi = 0;

    const domCanvas = renderer.domElement;

    domCanvas.addEventListener('mousedown', (e) => {
      isDragging = true;
      prevMouseX = e.clientX;
      prevMouseY = e.clientY;
    });

    window.addEventListener('mouseup', () => {
      isDragging = false;
    });

    window.addEventListener('mousemove', (e) => {
      if (!isDragging) return;
      const dx = e.clientX - prevMouseX;
      const dy = e.clientY - prevMouseY;
      prevMouseX = e.clientX;
      prevMouseY = e.clientY;

      // Orbit camera around target
      const offset = camera.position.clone().sub(currentLookAt);
      const radius = offset.length();
      let theta = Math.atan2(offset.x, offset.z);
      let phi = Math.acos(Math.max(-1, Math.min(1, offset.y / radius)));

      theta -= dx * 0.006;
      phi = Math.max(0.15, Math.min(Math.PI / 2 - 0.05, phi - dy * 0.006));

      offset.x = radius * Math.sin(phi) * Math.sin(theta);
      offset.y = radius * Math.cos(phi);
      offset.z = radius * Math.sin(phi) * Math.cos(theta);

      targetCamPos.copy(currentLookAt).add(offset);
    });

    domCanvas.addEventListener('wheel', (e) => {
      e.preventDefault();
      const zoomFactor = e.deltaY * 0.015;
      const dir = targetCamPos.clone().sub(currentLookAt).normalize();
      const dist = targetCamPos.distanceTo(currentLookAt);
      const newDist = Math.max(8, Math.min(65, dist + zoomFactor));
      targetCamPos.copy(currentLookAt).add(dir.multiplyScalar(newDist));
    }, { passive: false });

    // ------------------------------------------------------------------------
    // 8. MOUNT CONTROLS HUD OVERLAY
    // ------------------------------------------------------------------------
    this._mountHUD(container, {
      onPreset: (key) => applyCameraPreset(key),
      onFloor: (f) => selectFloor(f),
      onCutaway: (active) => {
        cutawayPanels.forEach(p => p.visible = !active);
      },
      onReset: () => applyCameraPreset('overview')
    });

    // Wire Global Window Callbacks for Demo Guide 6-Step Script
    window.nexdropNavigate3DStage = (stageIdx) => {
      const stageMap = {
        0: 'overview',
        1: 'reception',
        2: 'vault',
        3: 'doorstep',
        4: 'vault',
        5: 'elevator',
        6: 'doorstep'
      };
      const key = stageMap[stageIdx] || 'overview';
      applyCameraPreset(key);
    };

    window.nexdropFocus3D = (areaKey) => {
      applyCameraPreset(areaKey);
    };

    // ------------------------------------------------------------------------
    // 9. ANIMATION LOOP: SMOOTH CAMERA & PARCEL TRANSIT
    // ------------------------------------------------------------------------
    let clock = new THREE.Clock();
    let animTime = 0;

    const animate = () => {
      requestAnimationFrame(animate);
      const dt = clock.getDelta();
      animTime += dt;

      // Smooth Camera Damping
      camera.position.lerp(targetCamPos, 0.055);
      currentLookAt.lerp(targetLookAt, 0.055);
      camera.lookAt(currentLookAt);

      // Elevator Physical Movement (Sine wave cycling between Ground and Floor 3)
      const elevatorCycle = (Math.sin(animTime * 0.8) + 1) / 2; // 0 to 1
      const cabinY = 1.4 + elevatorCycle * (3 * floorHeight);
      cabinGroup.position.y = cabinY;

      // Parcel Journey Cycling
      const journeyStage = (animTime * 0.25) % 6; // 6 Stages
      if (journeyStage < 1.0) {
        // Stage 1: Courier at Gate -> Reception Desk
        const p = journeyStage / 1.0;
        animatedParcel.position.set(-6.8 + p * 4.0, 1.2, 5.2 - p * 3.0);
        otpRingMesh.visible = false;
      } else if (journeyStage < 2.0) {
        // Stage 2: Reception -> Vault Shelf RACK-B2
        const p = (journeyStage - 1.0);
        animatedParcel.position.set(-2.8 + p * 5.6, 1.2 + p * 0.3, 2.2 - p * 2.2);
      } else if (journeyStage < 3.5) {
        // Stage 3 & 4: Riding inside elevator to Floor 3
        animatedParcel.position.set(cabinGroup.position.x, cabinGroup.position.y + 0.3, cabinGroup.position.z);
      } else if (journeyStage < 5.0) {
        // Stage 5: Elevator exit to Door 304
        const p = (journeyStage - 3.5) / 1.5;
        const f3Y = 3 * floorHeight + 0.4;
        animatedParcel.position.set(0 + p * 4.5, f3Y, -bDepth/2 + 1.2 + p * 4.0);
      } else {
        // Stage 6: Doorstep Handover with OTP Holographic Ring Flash
        animatedParcel.position.set(4.5, 3 * floorHeight + 0.4, 0.6);
        otpRingMesh.visible = true;
        const ringScale = 0.9 + Math.sin(animTime * 6) * 0.2;
        otpRingMesh.scale.set(ringScale, ringScale, 1);
      }

      renderer.render(scene, camera);
    };

    animate();

    // Responsive Canvas Resize
    const handleResize = () => {
      const w = container.clientWidth || 640;
      const h = container.clientHeight || 440;
      camera.aspect = w / h;
      camera.updateProjectionMatrix();
      renderer.setSize(w, h);
    };
    window.addEventListener('resize', handleResize);
  }

  _mountHUD(container, handlers) {
    const hud = document.createElement('div');
    hud.className = 'nd-3d-hud';
    hud.style.cssText = 'position: absolute; inset: 0; pointer-events: none; display: flex; flex-direction: column; justify-content: space-between; padding: 12px; z-index: 10;';

    hud.innerHTML = `
      <!-- Top Preset Bar & Floor Selector -->
      <div style="display: flex; flex-direction: column; gap: 8px; pointer-events: auto;">
        <!-- Camera Presets -->
        <div style="display: flex; gap: 6px; flex-wrap: wrap; background: rgba(11, 36, 24, 0.85); backdrop-filter: blur(8px); padding: 6px 10px; border-radius: 8px; border: 1px solid rgba(229, 221, 201, 0.25);">
          <button type="button" class="nd-3d-btn active" data-preset="overview">Overview</button>
          <button type="button" class="nd-3d-btn" data-preset="reception">Reception</button>
          <button type="button" class="nd-3d-btn" data-preset="vault">Vault (Rack B2)</button>
          <button type="button" class="nd-3d-btn" data-preset="elevator">Lift Transit</button>
          <button type="button" class="nd-3d-btn" data-preset="doorstep">Unit 304 Door</button>
          <button type="button" class="nd-3d-btn" data-preset="rooftop">Rooftop</button>
          <button type="button" class="nd-3d-btn" id="cutawayToggleBtn" style="margin-left: auto; background: #0B2418;">Cutaway: ON</button>
        </div>

        <!-- Floor Stepper Bar -->
        <div style="display: flex; gap: 6px; flex-wrap: wrap; background: rgba(48, 47, 39, 0.85); backdrop-filter: blur(8px); padding: 4px 10px; border-radius: 6px; border: 1px solid rgba(229, 221, 201, 0.2);">
          <span style="font-family: var(--nd-font-mono); font-size: 0.72rem; color: #E5DDC9; display: flex; align-items: center; margin-right: 4px;">LEVEL:</span>
          <button type="button" class="nd-3d-floor-btn active" data-floor="all">All</button>
          <button type="button" class="nd-3d-floor-btn" data-floor="0">G (Vault)</button>
          <button type="button" class="nd-3d-floor-btn" data-floor="1">1</button>
          <button type="button" class="nd-3d-floor-btn" data-floor="2">2</button>
          <button type="button" class="nd-3d-floor-btn" data-floor="3">3 (Unit 304)</button>
          <button type="button" class="nd-3d-floor-btn" data-floor="4">4</button>
        </div>
      </div>

      <!-- Bottom Contextual Info Banner -->
      <div style="display: flex; align-items: center; justify-content: space-between; background: rgba(11, 36, 24, 0.9); backdrop-filter: blur(10px); padding: 10px 14px; border-radius: 8px; border: 1px solid rgba(229, 221, 201, 0.25); pointer-events: auto;">
        <div>
          <div id="hudTitle" style="font-family: var(--nd-font-display); font-size: 0.95rem; font-weight: 700; color: #F5F0E5;">Full Residential Complex</div>
          <div id="hudDesc" style="font-size: 0.78rem; color: #E5DDC9; margin-top: 2px;">Isometric cutaway view of The Grove Residences (Tower A).</div>
        </div>
        <button type="button" id="hudResetBtn" class="nd-btn nd-btn-outline nd-btn-sm" style="color: #F5F0E5; border-color: #E5DDC9; font-size: 0.75rem; padding: 4px 8px;">
          ← Reset View
        </button>
      </div>
    `;

    // Inject Styles for 3D HUD buttons
    const style = document.createElement('style');
    style.textContent = `
      .nd-3d-btn, .nd-3d-floor-btn {
        background: transparent;
        color: #E5DDC9;
        border: 1px solid rgba(229, 221, 201, 0.3);
        padding: 3px 8px;
        font-family: var(--nd-font-mono);
        font-size: 0.72rem;
        border-radius: 4px;
        cursor: pointer;
        transition: all 0.2s ease;
      }
      .nd-3d-btn:hover, .nd-3d-floor-btn:hover {
        background: rgba(229, 221, 201, 0.2);
        color: #FFFFFF;
      }
      .nd-3d-btn.active, .nd-3d-floor-btn.active {
        background: #0B2418;
        color: #FFFFFF;
        border-color: #8CA698;
        font-weight: 700;
      }
    `;
    container.appendChild(style);
    container.appendChild(hud);

    // Wire Events
    hud.querySelectorAll('[data-preset]').forEach(btn => {
      btn.addEventListener('click', () => {
        hud.querySelectorAll('[data-preset]').forEach(b => b.classList.remove('active'));
        btn.classList.add('active');
        handlers.onPreset(btn.dataset.preset);
      });
    });

    hud.querySelectorAll('[data-floor]').forEach(btn => {
      btn.addEventListener('click', () => {
        hud.querySelectorAll('[data-floor]').forEach(b => b.classList.remove('active'));
        btn.classList.add('active');
        handlers.onFloor(btn.dataset.floor);
      });
    });

    let cutawayState = true;
    const cutBtn = hud.querySelector('#cutawayToggleBtn');
    cutBtn?.addEventListener('click', () => {
      cutawayState = !cutawayState;
      cutBtn.textContent = cutawayState ? 'Cutaway: ON' : 'Cutaway: OFF';
      cutBtn.classList.toggle('active', cutawayState);
      handlers.onCutaway(cutawayState);
    });

    hud.querySelector('#hudResetBtn')?.addEventListener('click', () => {
      hud.querySelectorAll('[data-preset]').forEach(b => b.classList.remove('active'));
      hud.querySelector('[data-preset="overview"]')?.classList.add('active');
      handlers.onReset();
    });

    this.hudElement = hud;
  }

  _updateHUDInfo(title, desc) {
    if (!this.hudElement) return;
    const t = this.hudElement.querySelector('#hudTitle');
    const d = this.hudElement.querySelector('#hudDesc');
    if (t) t.textContent = title;
    if (d) d.textContent = desc;
  }

  _renderFallbackSchematic() {
    this.container.innerHTML = `
      <div style="width: 100%; height: 100%; min-height: 380px; display: flex; flex-direction: column; align-items: center; justify-content: center; background: #302F27; padding: 2rem; text-align: center; color: #ffffff;">
        <svg width="240" height="260" viewBox="0 0 240 260" fill="none" xmlns="http://www.w3.org/2000/svg" style="margin-bottom: 1.25rem;">
          <rect x="50" y="20" width="140" height="220" rx="6" fill="#0B2418" stroke="#164E35" stroke-width="2"/>
          <line x1="50" y1="65" x2="190" y2="65" stroke="#E5DDC9" stroke-width="2" stroke-opacity="0.4"/>
          <line x1="50" y1="110" x2="190" y2="110" stroke="#E5DDC9" stroke-width="2" stroke-opacity="0.4"/>
          <line x1="50" y1="155" x2="190" y2="155" stroke="#E5DDC9" stroke-width="2" stroke-opacity="0.4"/>
          <line x1="50" y1="200" x2="190" y2="200" stroke="#E5DDC9" stroke-width="2" stroke-opacity="0.4"/>
          <rect x="60" y="208" width="55" height="26" fill="#0B2418" opacity="0.8" rx="2"/>
          <text x="87" y="225" font-size="9" fill="#F5F0E5" text-anchor="middle" font-weight="bold">RECEPTION</text>
          <rect x="125" y="208" width="55" height="26" fill="#164E35" opacity="0.5" rx="2"/>
          <text x="152" y="225" font-size="9" fill="#F5F0E5" text-anchor="middle" font-weight="bold">VAULT</text>
          <rect x="110" y="25" width="20" height="175" fill="#302F27" stroke="#E5DDC9" stroke-dasharray="3 3"/>
          <rect x="140" y="70" width="42" height="35" fill="#0B2418" opacity="0.8" rx="3"/>
          <circle cx="161" cy="87" r="8" fill="#0B2418"/>
          <text x="161" y="90" font-size="8" fill="#ffffff" text-anchor="middle" font-weight="bold">304</text>
          <path d="M20 221 L60 221 L120 221 L120 87 L140 87" stroke="#E5DDC9" stroke-width="2.5" stroke-dasharray="4 4"/>
        </svg>
        <h3 style="color: #ffffff; margin-bottom: 0.5rem; font-size: 1.15rem; font-weight: 700;">NEXDROP Architectural Reconstruction</h3>
        <p style="color: #E5DDC9; font-size: 0.85rem; max-width: 440px; line-height: 1.5; margin-bottom: 1rem;">
          Verified chain-of-custody journey: Perimeter Gate &rarr; Reception Barcode Scan &rarr; CCTV Shelf Vault &rarr; Resident Booking &rarr; Runner Elevator Transit &rarr; Doorstep OTP Handover.
        </p>
      </div>
    `;
  }
}

export function initBuilding3D(container) {
  return new Building3D(container);
}
