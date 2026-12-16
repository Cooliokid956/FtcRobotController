package org.firstinspires.ftc.teamcode;

import com.qualcomm.robotcore.eventloop.opmode.OpMode;
import com.qualcomm.robotcore.eventloop.opmode.TeleOp;
import com.qualcomm.robotcore.hardware.CRServo;
import com.qualcomm.robotcore.hardware.DcMotor;
import com.qualcomm.robotcore.hardware.DcMotorEx;
import com.qualcomm.robotcore.hardware.DcMotorSimple;
import com.qualcomm.robotcore.hardware.Servo;
import com.qualcomm.robotcore.util.ElapsedTime;

@TeleOp(name = "BioBuzz")
public class BioBuzz extends OpMode {

    // ---- Shooter constants ----
    private static final double LAUNCH_TICKS_PER_REV = 28;      // bare 6000 rpm motor
    private static final double LAUNCH_TARGET_RPM = 3600;       // tune this on the field
    private static final double LAUNCH_TARGET_TPS = LAUNCH_TARGET_RPM / 60.0 * LAUNCH_TICKS_PER_REV;
    private static final double LAUNCH_TOLERANCE_TPS = 50;      // "up to speed" window
    private static final double SIM_INTAKE_POWER = 0.2;         // shooter intake speed while intaking
    private static final double SIM_BACKUP_TIME = 0.1;          // seconds the shooter intake backs up
    private static final double SIM_BACKUP_POWER = 0.4;

    // --- Lift Constants ---
    private static final int LIFT_TOP = 677;               // single source of truth for the top position
    private static final double LIFTED_DRIVE_SCALE = 0.4;  // 40% drive speed while lifted

    private boolean liftUp, openBasket, lastLeftBumper, lastgamepadY, flowerOut, lastgamepadX; // all default to false
    private boolean shooting, feeding;
    private final ElapsedTime shootTimer = new ElapsedTime();

    private DcMotorEx frontLeftMotor, frontRightMotor, backLeftMotor, backRightMotor;
    private DcMotorEx intakeMotor, shooterIntakeMotor, launchMotor, liftMotor;
    private CRServo leftServo, rightServo;
    private Servo basketServo, flowerServo;

    @Override
    public void init() {
        frontLeftMotor = hardwareMap.get(DcMotorEx.class, "frontLeft");
        frontRightMotor = hardwareMap.get(DcMotorEx.class, "frontRight");
        backLeftMotor = hardwareMap.get(DcMotorEx.class, "backLeft");
        backRightMotor = hardwareMap.get(DcMotorEx.class, "backRight");
        intakeMotor = hardwareMap.get(DcMotorEx.class, "im");
        shooterIntakeMotor = hardwareMap.get(DcMotorEx.class, "sim");
        launchMotor = hardwareMap.get(DcMotorEx.class, "launchm");
        liftMotor = hardwareMap.get(DcMotorEx.class, "liftm");   // CHECK: use your real lift motor name
        leftServo = hardwareMap.get(CRServo.class, "ls");
        rightServo = hardwareMap.get(CRServo.class, "rs");
        basketServo = hardwareMap.get(Servo.class, "bs");
        flowerServo = hardwareMap.get(Servo.class, "fs");

        leftServo.setDirection(DcMotorSimple.Direction.REVERSE);
        frontLeftMotor.setDirection(DcMotorSimple.Direction.REVERSE);
        shooterIntakeMotor.setDirection(DcMotorSimple.Direction.REVERSE);
        launchMotor.setDirection(DcMotorSimple.Direction.REVERSE);

        basketServo.setPosition(0.5);
        flowerServo.setPosition(0.5);

        shooterIntakeMotor.setZeroPowerBehavior(DcMotor.ZeroPowerBehavior.BRAKE);
        for (DcMotorEx m : new DcMotorEx[]{frontLeftMotor, frontRightMotor, backLeftMotor, backRightMotor}) {
            m.setZeroPowerBehavior(DcMotor.ZeroPowerBehavior.BRAKE);
        }
        launchMotor.setMode(DcMotor.RunMode.RUN_USING_ENCODER);

        liftMotor.setMode(DcMotor.RunMode.STOP_AND_RESET_ENCODER);
        liftMotor.setTargetPosition(0);
        liftMotor.setMode(DcMotor.RunMode.RUN_TO_POSITION);
        liftMotor.setPower(1);
    }

    @Override
    public void loop() {
        // ---------------- Drive (mecanum) ----------------
        double y = gamepad1.left_stick_y, x = -gamepad1.left_stick_x, turn = gamepad1.right_stick_x;
        double scale = liftUp ? LIFTED_DRIVE_SCALE : 1.0;
        double[] p = {y + x - turn, y - x + turn, y - x - turn, y + x + turn}; // fl, fr, bl, br
        double max = Math.max(1.0, Math.max(Math.max(Math.abs(p[0]), Math.abs(p[1])), Math.max(Math.abs(p[2]), Math.abs(p[3]))));
        frontLeftMotor.setPower(p[0] / max * scale);
        frontRightMotor.setPower(p[1] / max * scale);
        backLeftMotor.setPower(p[2] / max * scale);
        backRightMotor.setPower(p[3] / max * scale);

        // ---------------- Shooter: hold right trigger ----------------
        // Spin up -> brief backup -> feed continuously for as long as the trigger is held.
        boolean wantShoot = gamepad1.right_trigger > 0.5;
        double velocity = launchMotor.getVelocity();

        if (wantShoot) {
            if (!shooting) {            // trigger just pressed
                shooting = true;
                feeding = false;
                shootTimer.reset();
            }
            launchMotor.setVelocity(LAUNCH_TARGET_TPS);
            intakeMotor.setPower(1);
            leftServo.setPower(0);
            rightServo.setPower(0);

            if (!feeding) {
                boolean backedUp = shootTimer.seconds() >= SIM_BACKUP_TIME;
                shooterIntakeMotor.setPower(backedUp ? 0 : -SIM_BACKUP_POWER);
                if (backedUp && velocity >= LAUNCH_TARGET_TPS - LAUNCH_TOLERANCE_TPS) {
                    feeding = true;     // once feeding starts it never stops until the trigger is released
                }
            }
            if (feeding) shooterIntakeMotor.setPower(1);
        } else {
            shooting = false;
            feeding = false;
            launchMotor.setVelocity(0);

            // ---------------- Intake: hold left trigger ----------------
            boolean intaking = gamepad1.left_trigger > 0.5;
            double in = intaking ? 1 : 0;
            leftServo.setPower(in);
            rightServo.setPower(in);
            intakeMotor.setPower(in);
            shooterIntakeMotor.setPower(intaking ? SIM_INTAKE_POWER : 0);
        }

        // ---------------- Flower servo: X toggles ----------------
        boolean gamepadX = gamepad1.x;
        if (gamepadX && !lastgamepadX) flowerOut = !flowerOut;
        lastgamepadX = gamepadX;
        flowerServo.setPosition(flowerOut ? 1 : 0.5);

        // ---------------- Lift: left bumper toggles ----------------
        boolean leftBumper = gamepad1.left_bumper;
        if (leftBumper && !lastLeftBumper) liftUp = !liftUp;
        lastLeftBumper = leftBumper;
        liftMotor.setTargetPosition(liftUp ? LIFT_TOP : 0);

        // ---------------- Basket: Y toggles ----------------
        boolean gamepadY = gamepad1.y;
        if (gamepadY && !lastgamepadY) openBasket = !openBasket;
        lastgamepadY = gamepadY;
        basketServo.setPosition(openBasket ? 1 : 0.5);   // CHECK: your open/closed positions

        telemetry.addData("Shooting", shooting);
        telemetry.addData("Feeding", feeding);
        telemetry.addData("Launch RPM", velocity / LAUNCH_TICKS_PER_REV * 60.0);
        telemetry.update();
    }

    @Override
    public void stop() {
        launchMotor.setVelocity(0);
        shooterIntakeMotor.setPower(0);
        intakeMotor.setPower(0);
    }
}