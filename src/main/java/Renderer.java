
package rendering;

import org.joml.Matrix4f;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11;

import game.Window;

public class Renderer {

    private GameObject[] tableObjects;
    private GameObject[] playfieldLightObjects;
    private GameObject[] bumperGlowObjects;
    private GameObject[] bumperObjects;
    private GameObject[] launcherObjects;
    private GameObject[] cabinetDetailObjects;
    private GameObject[] backboxObjects;
    private GameObject[] scoreboardObjects;
    private int displayedScore = Integer.MIN_VALUE;
    private int displayedBalls = Integer.MIN_VALUE;
    private String displayedStatus = "";
    private ShaderProgram shaderProgram;
    private Camera2D camera;
    private Matrix4f angledProjection;
    private Window window;
    private game.GameSimulation simulation;
    private GameObject[] ballObjects;

    public void init(Window window, game.GameSimulation simulation) {
        this.window = window;
        this.simulation = simulation;

        GL.createCapabilities();

        GL11.glClearColor(0.025f, 0.035f, 0.065f, 1.0f);

        // Alpha blending lets translucent light and glow layers accumulate.
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);

        camera = new Camera2D(720.0f, 1200.0f);
        angledProjection = createAngledProjection();

        shaderProgram = new ShaderProgram(
                "shaders/basic.vert",
                "shaders/basic.frag"
        );

        tableObjects = new GameObject[] {
            // Front cabinet wall.
            cabinetPanel(
                    18, -35, 707, -35, 707, 35, 18, 35,
                    0.075f, 0.13f, 0.23f
            ),

            // Cabinet side panels.
            cabinetPanel(
                    18, 35, 40, 35, 43, 1165, 27, 1165,
                    0.055f, 0.11f, 0.21f
            ),
            cabinetPanel(
                    680, 35, 707, 35, 693, 1165, 677, 1165,
                    0.12f, 0.21f, 0.34f
            ),

            // Playfield background.
            rectangle(
                    40, 40, 640, 1120,
                    0.06f, 0.09f, 0.17f
            ),

            // Side rails.
            rectangle(
                    55, 70, 12, 1060,
                    0.15f, 0.65f, 1.0f
            ),
            rectangle(
                    684, 70, 12, 1060,
                    0.15f, 0.65f, 1.0f
            ),

            // Top rail.
            rectangle(
                    55, 1118, 641, 12,
                    0.15f, 0.65f, 1.0f
            ),

            // Rail bevels.
            rectangle(55, 70, 3, 1060, 0.46f, 0.86f, 1.0f),
            rectangle(58, 70, 4, 1060, 0.22f, 0.73f, 0.98f),
            rectangle(67, 70, 4, 1060, 0.035f, 0.21f, 0.38f),

            rectangle(691, 70, 4, 1060, 0.46f, 0.86f, 1.0f),
            rectangle(686, 70, 3, 1060, 0.22f, 0.73f, 0.98f),
            rectangle(680, 70, 4, 1060, 0.035f, 0.21f, 0.38f),

            rectangle(55, 1127, 641, 3, 0.46f, 0.86f, 1.0f),
            rectangle(55, 1114, 641, 4, 0.035f, 0.21f, 0.38f),

            // Launcher lane base, aligned with the simulation's lane.
            rectangle(628, 40, 52, 1060, 0.035f, 0.055f, 0.095f),

            // Soft cast shadows: broad faint silhouettes first, then tighter
            // darker silhouettes. Draw before supports and flippers.
            flipperLayer(175 - 5, 198 - 15, 125, 38, false,
                    0.008f, 0.012f, 0.025f, 0.10f),
            flipperLayer(545 + 5, 198 - 15, 125, 38, true,
                    0.008f, 0.012f, 0.025f, 0.10f),
            flipperLayer(175 - 3, 198 - 15, 121, 34, false,
                    0.008f, 0.012f, 0.025f, 0.17f),
            flipperLayer(545 + 3, 198 - 15, 121, 34, true,
                    0.008f, 0.012f, 0.025f, 0.17f),
            flipperLayer(175, 198 - 15, 115, 28, false,
                    0.008f, 0.012f, 0.025f, 0.28f),
            flipperLayer(545, 198 - 15, 115, 28, true,
                    0.008f, 0.012f, 0.025f, 0.28f),

            // Flipper supports.
            rectangle(
                    175, 180, 130, 18,
                    0.85f, 0.45f, 0.12f
            ),
            rectangle(
                    415, 180, 130, 18,
                    0.85f, 0.45f, 0.12f
            ),

            // Flippers.
            flipper(175, 198, 115, 28, false, 1.0f, 0.72f, 0.18f),
            flipper(545, 198, 115, 28, true, 1.0f, 0.72f, 0.18f)
        };

        // Soft playfield lighting.
        playfieldLightObjects = new GameObject[16];
        for (int i = 0; i < playfieldLightObjects.length; i++) {
            float t = i / (float) (playfieldLightObjects.length - 1);
            float radiusX = 280.0f - 225.0f * t;
            float radiusY = 495.0f - 395.0f * t;
            playfieldLightObjects[i] = lightEllipse(
                    355.0f, 625.0f, radiusX, radiusY,
                    0.42f, 0.63f, 0.92f, 0.014f
            );
        }

        // Colored bumper halos. Each bumper gets multiple translucent rings,
        // from widest/faintest to narrowest/brightest.
        bumperGlowObjects = new GameObject[] {
            glowCircle(285, 865, 88, 1.00f, 0.20f, 0.30f, 0.06f),
            glowCircle(285, 865, 72, 1.00f, 0.20f, 0.30f, 0.09f),
            glowCircle(285, 865, 58, 1.00f, 0.20f, 0.30f, 0.12f),
            glowCircle(285, 865, 47, 1.00f, 0.20f, 0.30f, 0.16f),

            glowCircle(435, 865, 88, 0.20f, 0.85f, 1.00f, 0.06f),
            glowCircle(435, 865, 72, 0.20f, 0.85f, 1.00f, 0.09f),
            glowCircle(435, 865, 58, 0.20f, 0.85f, 1.00f, 0.12f),
            glowCircle(435, 865, 47, 0.20f, 0.85f, 1.00f, 0.16f),

            glowCircle(360, 985, 88, 0.75f, 0.30f, 1.00f, 0.06f),
            glowCircle(360, 985, 72, 0.75f, 0.30f, 1.00f, 0.09f),
            glowCircle(360, 985, 58, 0.75f, 0.30f, 1.00f, 0.12f),
            glowCircle(360, 985, 47, 0.75f, 0.30f, 1.00f, 0.16f)
        };

        bumperObjects = createBumperObjects();
        launcherObjects = createLauncherObjects();
        cabinetDetailObjects = createCabinetDetailObjects();
        backboxObjects = createBackboxObjects();
        refreshScoreboard();

        game.Vec2 ballPosition = simulation.ball().position();
        float ballRadius = simulation.ball().radius();

        ballObjects = createBallObjects(
                ballPosition.x(),
                ballPosition.y(),
                ballRadius
        );
    }

    // Step 11: upright backbox housing, deliberately separate from the
    // perspective-projected playfield. Dimensions are in camera-view units.
    // The face is blank for now; scoreboard content is a later milestone.
    private GameObject[] createBackboxObjects() {
        java.util.List<GameObject> parts = new java.util.ArrayList<>();

        // Two sturdy supports rising from the far end of the cabinet.
        parts.add(rectangle(209, 1032, 17, 36, 0.045f, 0.075f, 0.13f));
        parts.add(rectangle(501, 1032, 17, 36, 0.045f, 0.075f, 0.13f));
        parts.add(rectangle(212, 1032, 4, 36, 0.24f, 0.34f, 0.47f));
        parts.add(rectangle(505, 1032, 4, 36, 0.24f, 0.34f, 0.47f));

        // Rear lip and raised backbox body. This face is intentionally
        // opaque and sits entirely above the top edge of the playfield.
        parts.add(rectangle(157, 1062, 412, 119, 0.035f, 0.06f, 0.105f));
        parts.add(rectangle(164, 1069, 398, 105, 0.095f, 0.15f, 0.235f));
        parts.add(rectangle(175, 1081, 376, 81, 0.008f, 0.017f, 0.035f));

        // Beveled corners and understated metallic rim.
        parts.add(rectangle(157, 1178, 412, 4, 0.35f, 0.49f, 0.64f));
        parts.add(rectangle(157, 1062, 412, 4, 0.22f, 0.33f, 0.45f));
        parts.add(rectangle(157, 1062, 4, 119, 0.23f, 0.34f, 0.47f));
        parts.add(rectangle(565, 1062, 4, 119, 0.32f, 0.43f, 0.56f));

        // Cyan edge illumination echoes the rest of the machine.
        parts.add(rectangle(169, 1168, 388, 3, 0.13f, 0.67f, 0.96f));
        parts.add(rectangle(169, 1074, 388, 2, 0.07f, 0.37f, 0.63f));
        parts.add(rectangle(169, 1074, 2, 97, 0.10f, 0.54f, 0.82f));
        parts.add(rectangle(555, 1074, 2, 97, 0.10f, 0.54f, 0.82f));

        // Empty inset display glass: no text, scores, or invented HUD yet.
        parts.add(rectangle(188, 1090, 350, 64, 0.012f, 0.027f, 0.053f));
        parts.add(rectangle(190, 1150, 346, 2, 0.09f, 0.20f, 0.33f));
        parts.add(rectangle(192, 1093, 2, 54, 0.045f, 0.11f, 0.20f));

        return parts.toArray(new GameObject[0]);
    }

    // Step 12: live, renderer-only scoreboard using compact pixel lettering.
    // Geometry is rebuilt only when the displayed values change, not each frame.
    // Readability-focused scoreboard layout inside the existing backbox glass.
    // Text changes only when score, ball count or game status changes.
    private void refreshScoreboard() {
        int score = Math.max(0, simulation.score());
        int balls = Math.max(0, simulation.ballsRemaining());
        String status = simulation.gameOver()
                ? "GAME OVER"
                : simulation.ballInLauncher() ? "READY" : "PLAYING";

        // Reuse the existing score geometry until something visible changes.
        if (scoreboardObjects != null
                && score == displayedScore
                && balls == displayedBalls
                && status.equals(displayedStatus)) {
            return;
        }

        if (scoreboardObjects != null) {
            for (GameObject object : scoreboardObjects) {
                object.cleanup();
            }
        }

        displayedScore = score;
        displayedBalls = balls;
        displayedStatus = status;

        java.util.List<GameObject> parts = new java.util.ArrayList<>();

        // Backbox display glass bounds: x 188..538, y 1090..1154.
        // The 5x7 font extends upward from its supplied baseline.
        final float displayLeft = 188.0f;
        final float displayWidth = 350.0f;
        final float displayRight = displayLeft + displayWidth;

        // Row 1: game title and player indicator.
        final float titleSize = 1.70f;
        parts.add(pixelText("ONLINE PINBALL", 202.0f, 1139.0f, titleSize,
                0.34f, 0.78f, 1.0f));
        parts.add(pixelText("P1", 505.0f, 1139.0f, titleSize,
                1.0f, 0.76f, 0.32f));

        // Row 2: eight-digit score, centered with no competing SCORE label.
        final float scoreSize = 3.25f;
        String scoreText = String.format(java.util.Locale.ROOT,
                "%08d", Math.min(score, 99999999));
        float scoreX = displayLeft
                + (displayWidth - pixelTextWidth(scoreText, scoreSize)) * 0.5f;
        parts.add(pixelText(scoreText, scoreX, 1115.0f, scoreSize,
                0.62f, 0.94f, 1.0f));

        // Fine dividing line between the large score and the status bar.
        parts.add(rectangle(202.0f, 1109.0f, 322.0f, 1.0f,
                0.09f, 0.24f, 0.39f));

        // Row 3: ball count at the left, unobstructed status at the right.
        final float infoSize = 1.60f;
        String ballText = String.format(java.util.Locale.ROOT,
                "BALL %02d", Math.min(balls, 99));
        parts.add(pixelText(ballText, 203.0f, 1095.0f, infoSize,
                0.72f, 0.85f, 0.96f));

        float statusSize = 1.60f;
        float statusWidth = pixelTextWidth(status, statusSize);
        float statusX = displayRight - 15.0f - statusWidth;
        float statusRed = simulation.gameOver() ? 1.0f : 0.45f;
        float statusGreen = simulation.gameOver() ? 0.35f
                : (simulation.ballInLauncher() ? 0.88f : 0.92f);
        float statusBlue = simulation.gameOver() ? 0.36f
                : (simulation.ballInLauncher() ? 0.36f : 0.71f);
        parts.add(pixelText(status, statusX, 1095.0f, statusSize,
                statusRed, statusGreen, statusBlue));

        scoreboardObjects = parts.toArray(new GameObject[0]);
    }

    private float pixelTextWidth(String value, float pixelSize) {
        if (value == null || value.isEmpty()) {
            return 0.0f;
        }
        return (value.length() * 6.0f - 1.0f) * pixelSize;
    }

    // Each character is a 5x7 bitmap, packed as seven 5-bit rows.
    // All lit pixels for one text string share a single mesh and draw call.
    private GameObject pixelText(String value, float x, float y, float pixelSize,
                                 float red, float green, float blue) {
        java.util.ArrayList<Float> values = new java.util.ArrayList<>();
        float cursor = x;
        for (int ci = 0; ci < value.length(); ci++) {
            int[] glyph = glyph(value.charAt(ci));
            for (int row = 0; row < 7; row++) {
                for (int col = 0; col < 5; col++) {
                    if ((glyph[row] & (1 << (4 - col))) != 0) {
                        float px = cursor + col * pixelSize;
                        float py = y + (6 - row) * pixelSize;
                        appendQuad(values, px, py, pixelSize * 0.90f,
                                pixelSize * 0.90f);
                    }
                }
            }
            cursor += pixelSize * 6.0f;
        }
        float[] vertices = new float[values.size()];
        for (int i = 0; i < values.size(); i++) vertices[i] = values.get(i);
        Mesh mesh = new Mesh(vertices);
        Transform transform = new Transform();
        transform.setPosition(0, 0);
        transform.setScale(1, 1);
        transform.setRotation(0);
        return new GameObject(mesh, transform, red, green, blue, 1.0f);
    }

    private void appendQuad(java.util.List<Float> v, float x, float y,
                            float w, float h) {
        float[] quad = { x,y, x+w,y, x+w,y+h, x,y, x+w,y+h, x,y+h };
        for (float f : quad) v.add(f);
    }

    private int[] glyph(char c) {
        switch (Character.toUpperCase(c)) {
            case '0': return new int[]{14,17,19,21,25,17,14};
            case '1': return new int[]{4,12,4,4,4,4,14};
            case '2': return new int[]{14,17,1,2,4,8,31};
            case '3': return new int[]{30,1,1,14,1,1,30};
            case '4': return new int[]{2,6,10,18,31,2,2};
            case '5': return new int[]{31,16,30,1,1,17,14};
            case '6': return new int[]{6,8,16,30,17,17,14};
            case '7': return new int[]{31,1,2,4,8,8,8};
            case '8': return new int[]{14,17,17,14,17,17,14};
            case '9': return new int[]{14,17,17,15,1,2,12};
            case 'A': return new int[]{14,17,17,31,17,17,17};
            case 'B': return new int[]{30,17,17,30,17,17,30};
            case 'C': return new int[]{15,16,16,16,16,16,15};
            case 'D': return new int[]{30,17,17,17,17,17,30};
            case 'E': return new int[]{31,16,16,30,16,16,31};
            case 'F': return new int[]{31,16,16,30,16,16,16};
            case 'G': return new int[]{15,16,16,23,17,17,15};
            case 'H': return new int[]{17,17,17,31,17,17,17};
            case 'I': return new int[]{14,4,4,4,4,4,14};
            case 'J': return new int[]{7,2,2,2,18,18,12};
            case 'K': return new int[]{17,18,20,24,20,18,17};
            case 'L': return new int[]{16,16,16,16,16,16,31};
            case 'M': return new int[]{17,27,21,21,17,17,17};
            case 'N': return new int[]{17,25,21,19,17,17,17};
            case 'O': return new int[]{14,17,17,17,17,17,14};
            case 'P': return new int[]{30,17,17,30,16,16,16};
            case 'Q': return new int[]{14,17,17,17,21,18,13};
            case 'R': return new int[]{30,17,17,30,20,18,17};
            case 'S': return new int[]{15,16,16,14,1,1,30};
            case 'T': return new int[]{31,4,4,4,4,4,4};
            case 'U': return new int[]{17,17,17,17,17,17,14};
            case 'V': return new int[]{17,17,17,17,17,10,4};
            case 'W': return new int[]{17,17,17,21,21,21,10};
            case 'X': return new int[]{17,17,10,4,10,17,17};
            case 'Y': return new int[]{17,17,10,4,4,4,4};
            case 'Z': return new int[]{31,1,2,4,8,16,31};
            default:  return new int[]{0,0,0,0,0,0,0};
        }
    }

    // Cosmetic cabinet accents, drawn after the playfield and before the launcher.
    // All coordinates use the existing perspective-projected table space.
    private GameObject[] createCabinetDetailObjects() {
        java.util.List<GameObject> details = new java.util.ArrayList<>();

        // Thin brushed-steel strips running down the visible outer sides.
        // Their tapered geometry follows the cabinet's existing side panels.
        details.add(cabinetPanel(
                22, 42, 26, 42, 31, 1155, 28, 1155,
                0.28f, 0.38f, 0.51f));
        details.add(cabinetPanel(
                26, 42, 27.5f, 42, 32, 1155, 30.5f, 1155,
                0.53f, 0.65f, 0.77f));
        details.add(cabinetPanel(
                698, 42, 702, 42, 690, 1155, 687, 1155,
                0.30f, 0.40f, 0.54f));
        details.add(cabinetPanel(
                700, 42, 701.5f, 42, 689.5f, 1155, 688, 1155,
                0.60f, 0.72f, 0.82f));

        // Front fascia: narrow chrome edge and restrained brushed reflections.
        details.add(rectangle(28, 28, 669, 3,
                0.37f, 0.50f, 0.63f));
        details.add(rectangle(28, 24, 669, 2,
                0.14f, 0.22f, 0.34f));
        details.add(rectangle(92, 7, 535, 2,
                0.11f, 0.19f, 0.31f));
        details.add(rectangle(126, -12, 465, 1.5f,
                0.10f, 0.17f, 0.27f));
        details.add(rectangle(45, -30, 635, 2,
                0.035f, 0.055f, 0.09f));

        // Four small steel screws, each with a highlight and dark center.
        addCabinetFastener(details, 48, 9);
        addCabinetFastener(details, 678, 9);
        addCabinetFastener(details, 35, 1110);
        addCabinetFastener(details, 685, 1110);

        return details.toArray(new GameObject[0]);
    }

    private void addCabinetFastener(
            java.util.List<GameObject> details, float x, float y) {
        details.add(circleAlpha(x, y, 4.2f,
                0.035f, 0.065f, 0.11f, 1.0f));
        details.add(circleAlpha(x, y, 2.9f,
                0.58f, 0.69f, 0.80f, 1.0f));
        details.add(circleAlpha(x - 0.65f, y + 0.85f, 1.0f,
                0.94f, 0.97f, 1.0f, 1.0f));
    }

    // Launcher decoration is static and does not modify launch physics.
    private GameObject[] createLauncherObjects() {
        java.util.List<GameObject> parts = new java.util.ArrayList<>();

        // Recessed channel: dark edges and a lighter central track.
        parts.add(rectangle(632, 40, 48, 1060, 0.075f, 0.11f, 0.18f));
        parts.add(rectangle(637, 40, 37, 1060, 0.12f, 0.18f, 0.27f));
        parts.add(rectangle(641, 75, 29, 1025, 0.15f, 0.21f, 0.30f));

        // Divider ends at the existing opening into the playfield (y = 900).
        parts.add(rectangle(624, 40, 8, 860, 0.30f, 0.38f, 0.49f));
        parts.add(rectangle(625, 40, 2, 860, 0.65f, 0.78f, 0.87f));
        parts.add(rectangle(630, 40, 2, 860, 0.07f, 0.12f, 0.20f));
        parts.add(rectangle(634, 100, 2, 790, 0.12f, 0.70f, 0.95f));
        parts.add(rectangle(677, 100, 2, 990, 0.20f, 0.66f, 0.90f));

        // Repeated upward chevrons, painted into the channel.
        for (int i = 0; i < 5; i++) {
            float y = 185.0f + i * 140.0f;
            parts.add(launcherBar(650, y, 660, y + 13, 3,
                    0.20f, 0.57f, 0.79f));
            parts.add(launcherBar(660, y + 13, 670, y, 3,
                    0.20f, 0.57f, 0.79f));
        }

        // Fixed plunger shaft and spring, below the resting ball.
        parts.add(rectangle(646, 40, 28, 23, 0.035f, 0.05f, 0.08f));
        parts.add(rectangle(657, 40, 6, 23, 0.36f, 0.43f, 0.55f));
        parts.add(rectangle(658, 40, 2, 23, 0.78f, 0.85f, 0.93f));
        for (int i = 0; i < 4; i++) {
            float y = 42.0f + i * 4.0f;
            parts.add(launcherBar(650, y, 670, y + 3, 2.5f,
                    0.57f, 0.65f, 0.76f));
        }
        parts.add(rectangle(647, 59, 26, 6, 0.37f, 0.45f, 0.56f));
        parts.add(rectangle(647, 63, 26, 2, 0.85f, 0.91f, 0.97f));
        return parts.toArray(new GameObject[0]);
    }

    private GameObject launcherBar(float x1, float y1, float x2, float y2,
            float width, float red, float green, float blue) {
        float dx = x2 - x1;
        float dy = y2 - y1;
        float length = (float) Math.sqrt(dx * dx + dy * dy);
        float nx = -dy * width / (2.0f * length);
        float ny = dx * width / (2.0f * length);
        return cabinetPanel(x1 + nx, y1 + ny, x1 - nx, y1 - ny,
                x2 - nx, y2 - ny, x2 + nx, y2 + ny, red, green, blue);
    }

    // Preserve the nine-layer bumpers from the previous milestone.
    private GameObject[] createBumperObjects() {
        GameObject[] objects = new GameObject[27];
        int index = 0;
        index = addBumper(objects, index, 285, 865, 38, 1.00f, 0.20f, 0.30f);
        index = addBumper(objects, index, 435, 865, 38, 0.20f, 0.85f, 1.00f);
        addBumper(objects, index, 360, 985, 38, 0.75f, 0.30f, 1.00f);
        return objects;
    }

    private int addBumper(GameObject[] objects, int i, float x, float y,
            float r, float red, float green, float blue) {
        objects[i++] = lightEllipse(x + r * 0.08f, y - r * 0.72f,
                r * 0.95f, r * 0.30f, 0.01f, 0.02f, 0.04f, 0.22f);
        objects[i++] = circleAlpha(x, y - r * 0.10f, r * 1.08f,
                0.10f, 0.12f, 0.19f, 0.82f);
        objects[i++] = circleAlpha(x, y, r, 0.63f, 0.69f, 0.79f, 1.0f);
        objects[i++] = circleAlpha(x, y - r * 0.02f, r * 0.88f,
                red * 0.42f, green * 0.42f, blue * 0.42f, 1.0f);
        objects[i++] = circleAlpha(x, y + r * 0.04f, r * 0.74f,
                red, green, blue, 1.0f);
        objects[i++] = circleAlpha(x - r * 0.03f, y + r * 0.12f, r * 0.56f,
                tint(red, 0.28f), tint(green, 0.28f), tint(blue, 0.28f), 0.96f);
        objects[i++] = lightEllipse(x - r * 0.18f, y + r * 0.24f,
                r * 0.34f, r * 0.22f, 1.0f, 1.0f, 1.0f, 0.28f);
        objects[i++] = lightEllipse(x - r * 0.24f, y + r * 0.30f,
                r * 0.13f, r * 0.09f, 1.0f, 1.0f, 1.0f, 0.92f);
        objects[i++] = lightEllipse(x + r * 0.18f, y - r * 0.14f,
                r * 0.30f, r * 0.14f, 0.03f, 0.05f, 0.08f, 0.16f);
        return i;
    }

    private float tint(float channel, float amount) {
        return Math.max(0.0f, Math.min(1.0f, channel + (1.0f - channel) * amount));
    }

    private GameObject cabinetPanel(
            float bottomLeftX, float bottomLeftY,
            float bottomRightX, float bottomRightY,
            float topRightX, float topRightY,
            float topLeftX, float topLeftY,
            float red, float green, float blue
    ) {
        float[] vertices = {
                bottomLeftX, bottomLeftY,
                bottomRightX, bottomRightY,
                topRightX, topRightY,

                bottomLeftX, bottomLeftY,
                topRightX, topRightY,
                topLeftX, topLeftY
        };

        Mesh mesh = new Mesh(vertices);
        Transform transform = new Transform();
        transform.setPosition(0.0f, 0.0f);
        transform.setScale(1.0f, 1.0f);
        transform.setRotation(0.0f);

        return new GameObject(mesh, transform, red, green, blue, 1.0f);
    }

    private GameObject lightEllipse(
            float centerX, float centerY,
            float radiusX, float radiusY,
            float red, float green, float blue, float alpha
    ) {
        int segments = 64;
        float[] vertices = new float[segments * 6];

        for (int i = 0; i < segments; i++) {
            double angle1 = 2.0 * Math.PI * i / segments;
            double angle2 = 2.0 * Math.PI * (i + 1) / segments;
            int index = i * 6;
            vertices[index] = 0.0f;
            vertices[index + 1] = 0.0f;
            vertices[index + 2] = (float) Math.cos(angle1);
            vertices[index + 3] = (float) Math.sin(angle1);
            vertices[index + 4] = (float) Math.cos(angle2);
            vertices[index + 5] = (float) Math.sin(angle2);
        }

        Mesh mesh = new Mesh(vertices);
        Transform transform = new Transform();
        transform.setPosition(centerX, centerY);
        transform.setScale(radiusX, radiusY);
        transform.setRotation(0.0f);
        return new GameObject(mesh, transform, red, green, blue, alpha);
    }

    private GameObject glowCircle(
            float centerX,
            float centerY,
            float radius,
            float red,
            float green,
            float blue,
            float alpha
    ) {
        int segments = 56;
        float[] vertices = new float[segments * 6];

        for (int i = 0; i < segments; i++) {
            double angle1 = 2.0 * Math.PI * i / segments;
            double angle2 = 2.0 * Math.PI * (i + 1) / segments;
            int index = i * 6;

            vertices[index] = 0.5f;
            vertices[index + 1] = 0.5f;
            vertices[index + 2] = 0.5f + 0.5f * (float) Math.cos(angle1);
            vertices[index + 3] = 0.5f + 0.5f * (float) Math.sin(angle1);
            vertices[index + 4] = 0.5f + 0.5f * (float) Math.cos(angle2);
            vertices[index + 5] = 0.5f + 0.5f * (float) Math.sin(angle2);
        }

        Mesh mesh = new Mesh(vertices);
        Transform transform = new Transform();
        transform.setPosition(centerX - radius, centerY - radius);
        transform.setScale(radius * 2.0f, radius * 2.0f);
        transform.setRotation(0.0f);

        return new GameObject(mesh, transform, red, green, blue, alpha);
    }

    private GameObject rectangle(
            float x,
            float y,
            float width,
            float height,
            float red,
            float green,
            float blue
    ) {
        float[] vertices = {
                0, 0,
                1, 0,
                1, 1,

                0, 0,
                1, 1,
                0, 1
        };

        Mesh mesh = new Mesh(vertices);

        Transform transform = new Transform();
        transform.setPosition(x, y);
        transform.setScale(width, height);
        transform.setRotation(0.0f);

        return new GameObject(
                mesh,
                transform,
                red,
                green,
                blue,
                1.0f
        );
    }

    private GameObject flipper(
            float x,
            float y,
            float length,
            float thickness,
            boolean mirror,
            float red,
            float green,
            float blue
    ) {
        return flipperLayer(x, y, length, thickness, mirror,
                red, green, blue, 1.0f);
    }

    // Shared geometry for the opaque flipper and translucent shadow layers.
    private GameObject flipperLayer(
            float x, float y, float length, float thickness,
            boolean mirror, float red, float green, float blue, float alpha
    ) {
        float[] vertices = {
                0.00f, 0.30f,
                0.10f, 0.00f,
                0.78f, 0.18f,

                0.00f, 0.30f,
                0.78f, 0.18f,
                1.00f, 0.50f,

                0.00f, 0.30f,
                1.00f, 0.50f,
                0.78f, 0.82f,

                0.00f, 0.30f,
                0.78f, 0.82f,
                0.10f, 1.00f
        };

        Mesh mesh = new Mesh(vertices);
        Transform transform = new Transform();

        transform.setPosition(
                x,
                y - thickness / 2.0f + 65.0f
        );

        if (mirror) {
            transform.setScale(-length, thickness);
            transform.setRotation(25.0f);
        } else {
            transform.setScale(length, thickness);
            transform.setRotation(-25.0f);
        }

        return new GameObject(
                mesh,
                transform,
                red,
                green,
                blue,
                alpha
        );
    }

    // Metallic ball: layered shapes, using the existing alpha-capable geometry.
    private GameObject circleAlpha(
            float centerX, float centerY, float radius,
            float red, float green, float blue, float alpha
    ) {
        return glowCircle(centerX, centerY, radius, red, green, blue, alpha);
    }

    private GameObject[] createBallObjects(
            float centerX, float centerY, float radius
    ) {
        return new GameObject[] {
            // 0 - Contact shadow.
            lightEllipse(centerX + radius * 0.10f,
                    centerY - radius * 1.02f,
                    radius * 0.82f, radius * 0.28f,
                    0.01f, 0.015f, 0.03f, 0.42f),

            // 1 - Dark outer steel rim.
            circleAlpha(centerX, centerY, radius,
                    0.34f, 0.41f, 0.53f, 1.0f),

            // 2 - Darker lower-right steel mass.
            circleAlpha(centerX + radius * 0.12f,
                    centerY - radius * 0.10f, radius * 0.90f,
                    0.14f, 0.18f, 0.26f, 0.95f),

            // 3 - Brighter silver body.
            circleAlpha(centerX - radius * 0.06f,
                    centerY + radius * 0.06f, radius * 0.76f,
                    0.86f, 0.90f, 0.97f, 0.95f),

            // 4 - Soft upper glow.
            lightEllipse(centerX - radius * 0.14f,
                    centerY + radius * 0.18f,
                    radius * 0.42f, radius * 0.30f,
                    1.0f, 1.0f, 1.0f, 0.18f),

            // 5 - Cyan ambient rail reflection.
            lightEllipse(centerX + radius * 0.16f,
                    centerY - radius * 0.04f,
                    radius * 0.38f, radius * 0.10f,
                    0.25f, 0.75f, 1.0f, 0.42f),

            // 6 - Bright specular highlight.
            lightEllipse(centerX - radius * 0.28f,
                    centerY + radius * 0.27f,
                    radius * 0.16f, radius * 0.10f,
                    1.0f, 1.0f, 1.0f, 0.88f),

            // 7 - Subtle lower-right dark reflection.
            lightEllipse(centerX + radius * 0.24f,
                    centerY - radius * 0.22f,
                    radius * 0.22f, radius * 0.15f,
                    0.08f, 0.11f, 0.17f, 0.22f)
        };
    }

    private void updateBallObjects(float centerX, float centerY, float radius) {
        setEllipseTransform(ballObjects[0],
                centerX + radius * 0.10f, centerY - radius * 1.02f,
                radius * 0.82f, radius * 0.28f);
        setCircleTransform(ballObjects[1], centerX, centerY, radius);
        setCircleTransform(ballObjects[2],
                centerX + radius * 0.12f, centerY - radius * 0.10f,
                radius * 0.90f);
        setCircleTransform(ballObjects[3],
                centerX - radius * 0.06f, centerY + radius * 0.06f,
                radius * 0.76f);
        setEllipseTransform(ballObjects[4],
                centerX - radius * 0.14f, centerY + radius * 0.18f,
                radius * 0.42f, radius * 0.30f);
        setEllipseTransform(ballObjects[5],
                centerX + radius * 0.16f, centerY - radius * 0.04f,
                radius * 0.38f, radius * 0.10f);
        setEllipseTransform(ballObjects[6],
                centerX - radius * 0.28f, centerY + radius * 0.27f,
                radius * 0.16f, radius * 0.10f);
        setEllipseTransform(ballObjects[7],
                centerX + radius * 0.24f, centerY - radius * 0.22f,
                radius * 0.22f, radius * 0.15f);
    }

    private void setCircleTransform(
            GameObject object, float centerX, float centerY, float radius
    ) {
        object.getTransform().setPosition(centerX - radius, centerY - radius);
        object.getTransform().setScale(radius * 2.0f, radius * 2.0f);
        object.getTransform().setRotation(0.0f);
    }

    private void setEllipseTransform(
            GameObject object, float centerX, float centerY,
            float radiusX, float radiusY
    ) {
        object.getTransform().setPosition(centerX, centerY);
        object.getTransform().setScale(radiusX, radiusY);
        object.getTransform().setRotation(0.0f);
    }

    private Matrix4f createAngledProjection() {
        final float tableCenterX = 360.0f;
        final float nearWidthScale = 0.90f;
        final float depthPerspective = 0.00050f;
        final float nearScreenY = 85.0f;
        final float farScreenY = 1060.0f;
        final float tableHeight = 1200.0f;

        float verticalCoefficient =
                (farScreenY - nearScreenY)
                * (1.0f + depthPerspective * tableHeight)
                / tableHeight;

        Matrix4f tablePerspective = new Matrix4f().identity();
        tablePerspective.m00(nearWidthScale);
        tablePerspective.m10(tableCenterX * depthPerspective);
        tablePerspective.m30(tableCenterX * (1.0f - nearWidthScale));
        tablePerspective.m11(verticalCoefficient + nearScreenY * depthPerspective);
        tablePerspective.m31(nearScreenY);
        tablePerspective.m13(depthPerspective);

        return new Matrix4f(camera.getProjectionMatrix()).mul(tablePerspective);
    }

    public void render() {
        updateViewport();
        GL11.glClear(GL11.GL_COLOR_BUFFER_BIT);

        shaderProgram.bind();
        shaderProgram.setUniform("projection", angledProjection);

        for (int i = 0; i < tableObjects.length; i++) {
            tableObjects[i].render(shaderProgram);

            if (i == 3) {
                for (GameObject light : playfieldLightObjects) {
                    light.render(shaderProgram);
                }
            }

        }

        for (GameObject detail : cabinetDetailObjects) {
            detail.render(shaderProgram);
        }

        for (GameObject part : launcherObjects) {
            part.render(shaderProgram);
        }
        for (GameObject glow : bumperGlowObjects) {
            glow.render(shaderProgram);
        }
        for (GameObject part : bumperObjects) {
            part.render(shaderProgram);
        }

        game.Vec2 ballPosition = simulation.ball().position();
        float ballRadius = simulation.ball().radius();

        updateBallObjects(
                ballPosition.x(),
                ballPosition.y(),
                ballRadius
        );

        for (GameObject object : ballObjects) {
            object.render(shaderProgram);
        }

        // The backbox is upright, so it uses the camera projection rather
        // than the playfield homography. It does not affect gameplay.
        shaderProgram.setUniform("projection", camera.getProjectionMatrix());
        for (GameObject part : backboxObjects) {
            part.render(shaderProgram);
        }
        refreshScoreboard();
        for (GameObject part : scoreboardObjects) {
            part.render(shaderProgram);
        }

        shaderProgram.unbind();
    }

    public void cleanup() {
        if (tableObjects != null) {
            for (GameObject object : tableObjects) {
                object.cleanup();
            }
        }

        if (playfieldLightObjects != null) {
            for (GameObject light : playfieldLightObjects) {
                light.cleanup();
            }
        }

        if (bumperGlowObjects != null) {
            for (GameObject glow : bumperGlowObjects) {
                glow.cleanup();
            }
        }

        if (launcherObjects != null) {
            for (GameObject part : launcherObjects) {
                part.cleanup();
            }
        }
        if (cabinetDetailObjects != null) {
            for (GameObject detail : cabinetDetailObjects) {
                detail.cleanup();
            }
        }
        if (bumperObjects != null) {
            for (GameObject part : bumperObjects) {
                part.cleanup();
            }
        }

        if (ballObjects != null) {
            for (GameObject object : ballObjects) {
                object.cleanup();
            }
        }

        if (backboxObjects != null) {
            for (GameObject part : backboxObjects) {
                part.cleanup();
            }
        }

        if (scoreboardObjects != null) {
            for (GameObject part : scoreboardObjects) {
                part.cleanup();
            }
        }

        if (shaderProgram != null) {
            shaderProgram.cleanup();
        }
    }

    private void updateViewport() {
        int[] size = window.getFramebufferSize();
        int windowWidth = size[0];
        int windowHeight = size[1];

        if (windowWidth <= 0 || windowHeight <= 0) {
            return;
        }

        float worldAspect = camera.getWidth() / camera.getHeight();
        float windowAspect = (float) windowWidth / windowHeight;

        int viewportWidth;
        int viewportHeight;

        if (windowAspect > worldAspect) {
            viewportHeight = windowHeight;
            viewportWidth = Math.round(viewportHeight * worldAspect);
        } else {
            viewportWidth = windowWidth;
            viewportHeight = Math.round(viewportWidth / worldAspect);
        }

        int x = (windowWidth - viewportWidth) / 2;
        int y = (windowHeight - viewportHeight) / 2;

        GL11.glViewport(x, y, viewportWidth, viewportHeight);
    }
}
