package org.firstinspires.ftc.teamcode;

import static java.lang.Math.abs;
import static java.lang.Math.max;

import com.qualcomm.robotcore.eventloop.opmode.OpMode;
import com.qualcomm.robotcore.eventloop.opmode.TeleOp;
import com.qualcomm.robotcore.hardware.CRServo;
import com.qualcomm.robotcore.hardware.DcMotor;
import com.qualcomm.robotcore.hardware.DcMotorEx;
import com.qualcomm.robotcore.hardware.DcMotorSimple;
import com.qualcomm.robotcore.hardware.Servo;
import com.qualcomm.robotcore.util.ElapsedTime;

@TeleOp
public class BioBuzz extends OpMode {

    // ---- Shooter constants ----
    private static final double LAUNCH_TICKS_PER_REV = 28;
    private static final double LAUNCH_TARGET_RPM = 3600;
    private static final double LAUNCH_TARGET_TPS = LAUNCH_TARGET_RPM / 60.0 * LAUNCH_TICKS_PER_REV;
    private static final double LAUNCH_TOLERANCE_TPS = 50;    // resume feeding once velocity is within this of target
    private static final double LAUNCH_DROP_TPS = 150;        // pause feeding if velocity falls this far below target
    private static final double SIM_INTAKE_POWER = 0.2;
    private static final double SIM_BACKUP_TIME = 0.1;
    private static final double SIM_BACKUP_POWER = 0.4;
    private final ElapsedTime shootTimer = new ElapsedTime();
    private enum ShootState { IDLE, SPIN_UP, FEED, RECOVER }
    private ShootState shootState = ShootState.IDLE;

    // --- Lift Constants ---
    private static final int LIFT_TOP = 677;               // single source of truth for the top position
    private static final double LIFTED_DRIVE_SCALE = 0.4;  // 40% drive speed while lifted
    private boolean liftUp, openBasket, lastLeftBumper, lastgamepadY, homing, flowerOut, lastgamepadX; // all default to false
    private final ElapsedTime homeTimer = new ElapsedTime();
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
        liftMotor = hardwareMap.get(DcMotorEx.class,"lm");
        shooterIntakeMotor = hardwareMap.get(DcMotorEx.class, "sim");
        launchMotor = hardwareMap.get(DcMotorEx.class,"launchm");

        leftServo = hardwareMap.get(CRServo.class, "ls");
        rightServo = hardwareMap.get(CRServo.class, "rs");
        basketServo = hardwareMap.get(Servo.class, "bs");
        flowerServo = hardwareMap.get(Servo.class, "fs");

        basketServo.setPosition(0.5);
        flowerServo.setPosition(0.5);

        shooterIntakeMotor.setZeroPowerBehavior(DcMotor.ZeroPowerBehavior.BRAKE);

        leftServo.setDirection(DcMotorSimple.Direction.REVERSE);
        frontLeftMotor.setDirection(DcMotorSimple.Direction.REVERSE);
        liftMotor.setDirection(DcMotorSimple.Direction.REVERSE);
        shooterIntakeMotor.setDirection(DcMotorSimple.Direction.REVERSE);
        launchMotor.setDirection(DcMotorSimple.Direction.REVERSE);

        frontLeftMotor.setZeroPowerBehavior(DcMotor.ZeroPowerBehavior.BRAKE);
        frontRightMotor.setZeroPowerBehavior(DcMotor.ZeroPowerBehavior.BRAKE);
        backRightMotor.setZeroPowerBehavior(DcMotor.ZeroPowerBehavior.BRAKE);
        backLeftMotor.setZeroPowerBehavior(DcMotor.ZeroPowerBehavior.BRAKE);

        liftMotor.setZeroPowerBehavior(DcMotor.ZeroPowerBehavior.BRAKE);

        frontLeftMotor.setMode(DcMotor.RunMode.RUN_WITHOUT_ENCODER);
        frontRightMotor.setMode(DcMotor.RunMode.RUN_WITHOUT_ENCODER);
        backLeftMotor.setMode(DcMotor.RunMode.RUN_WITHOUT_ENCODER);
        backRightMotor.setMode(DcMotor.RunMode.RUN_WITHOUT_ENCODER);

        liftMotor.setMode(DcMotor.RunMode.STOP_AND_RESET_ENCODER);
        liftMotor.setMode(DcMotor.RunMode.RUN_USING_ENCODER);

    }

    @Override
    public void loop() {

        //Intake System with the servo and Intake Motor
        if (gamepad1.right_bumper){
            leftServo.setPower(1);
            rightServo.setPower(1);
        } else {
            leftServo.setPower(0);
            rightServo.setPower(0);
        }

        boolean gamepadX = gamepad1.x;

        if (gamepadX && !lastgamepadX) {
            flowerOut = !flowerOut;
        }
        lastgamepadX = gamepadX;

        flowerServo.setPosition(flowerOut ? 1 : 0.5);
        //Lift Mechanism
        boolean leftBumper = gamepad1.left_bumper;

        if (leftBumper && !lastLeftBumper) {
            liftUp = !liftUp;
            if (liftUp) {
                homing = false;
                liftMotor.setTargetPosition(677);
                liftMotor.setMode(DcMotor.RunMode.RUN_TO_POSITION);
            } else {
                homing = true;                       // start driving down to the hard stop
                homeTimer.reset();
                liftMotor.setMode(DcMotor.RunMode.RUN_USING_ENCODER);
            }
        }
        lastLeftBumper = leftBumper;

        if (liftUp) {
            boolean arrived = Math.abs(liftMotor.getCurrentPosition() - 669) <= 15;
            liftMotor.setPower(arrived ? 0.05 : 0.3);   // light hold at top
        } else if (homing) {
            liftMotor.setPower(-0.2);                   // slow, gentle push down

            // after a short grace period, if it has stopped moving, it's on the hard stop
            boolean stalled = homeTimer.seconds() > 0.4
                    && Math.abs(liftMotor.getVelocity()) < 10;
            boolean timedOut = homeTimer.seconds() > 3.0;   // safety so it never grinds forever

            if (stalled || timedOut) {
                liftMotor.setPower(0);
                liftMotor.setMode(DcMotor.RunMode.STOP_AND_RESET_ENCODER); // position = 0 here
                liftMotor.setMode(DcMotor.RunMode.RUN_USING_ENCODER);
                homing = false;
            }
        } else {
            liftMotor.setPower(0);                      // resting at bottom
        }

        boolean gamepadY = gamepad1.y;

        if (gamepadY && !lastgamepadY) {
            openBasket = !openBasket;
        }
        lastgamepadY = gamepadY;

        basketServo.setPosition(openBasket ? 0 : .5);


        //Shooter Mechanism
        boolean shootPressed = gamepad1.right_trigger >= 0.25;
        double launchVelocity = launchMotor.getVelocity();
        // One-sided check: overshooting the target never blocks the feed
        boolean atSpeed = launchVelocity >= LAUNCH_TARGET_TPS - LAUNCH_TOLERANCE_TPS;

        switch (shootState) {
            case IDLE:
                launchMotor.setVelocity(0);
                shooterIntakeMotor.setMode(DcMotor.RunMode.RUN_WITHOUT_ENCODER);
                if (gamepad1.right_bumper) {
                    shooterIntakeMotor.setPower(SIM_INTAKE_POWER);
                    intakeMotor.setPower(1);
                } else if (gamepad1.dpad_left) {
                    shooterIntakeMotor.setPower(-SIM_INTAKE_POWER);
                    intakeMotor.setPower(-1);
                } else {
                    shooterIntakeMotor.setPower(0);
                    intakeMotor.setPower(0);
                }

                if (shootPressed) {
                    launchMotor.setMode(DcMotor.RunMode.RUN_USING_ENCODER);
                    launchMotor.setVelocity(LAUNCH_TARGET_TPS);
                    shootTimer.reset();
                    shootState = ShootState.SPIN_UP;
                }
                break;

            case SPIN_UP:
                launchMotor.setVelocity(LAUNCH_TARGET_TPS);
                intakeMotor.setPower(1);

                boolean backedUp = shootTimer.seconds() >= SIM_BACKUP_TIME;
                shooterIntakeMotor.setPower(backedUp ? 0 : -SIM_BACKUP_POWER);

                if (!shootPressed) {
                    shootState = ShootState.IDLE;
                } else if (backedUp && atSpeed) {
                    shooterIntakeMotor.setPower(1);
                    shootState = ShootState.FEED;
                }
                break;

            case FEED:
                launchMotor.setVelocity(LAUNCH_TARGET_TPS);

                if (!shootPressed) {
                    shootState = ShootState.IDLE;
                } else if (launchVelocity < LAUNCH_TARGET_TPS - LAUNCH_DROP_TPS) {
                    // Wheel bogged down from a shot: stop feeding and wait for it to recover
                    shooterIntakeMotor.setPower(0);
                    shootState = ShootState.RECOVER;
                } else {
                    shooterIntakeMotor.setPower(1);
                }
                break;

            case RECOVER:
                launchMotor.setVelocity(LAUNCH_TARGET_TPS);
                shooterIntakeMotor.setPower(0);   // BRAKE zero-power behavior holds the next ball

                if (!shootPressed) {
                    shootState = ShootState.IDLE;
                } else if (atSpeed) {
                    shooterIntakeMotor.setPower(1);
                    shootState = ShootState.FEED;
                }
                break;
        }

        double
                y = gamepad1.left_stick_y,
                x = -gamepad1.left_stick_x,
                turn = gamepad1.right_stick_x,
                frontLeftPower = y + x - turn,
                frontRightPower = y - x + turn,
                backLeftPower = y - x - turn,
                backRightPower = y + x + turn;

        double maxRawPower = Math.max(1.0, max(max(abs(frontLeftPower), abs(backLeftPower)),
                max(abs(backRightPower), abs(frontRightPower))));

        // Slow the drivetrain while the lift is raised (or still coming down)
        boolean liftIsRaised = liftUp || liftMotor.getCurrentPosition() > 100;
        double driveScale = liftIsRaised ? LIFTED_DRIVE_SCALE : 1.0;

        frontLeftMotor.setPower(frontLeftPower / maxRawPower * driveScale);
        frontRightMotor.setPower(frontRightPower / maxRawPower * driveScale);
        backLeftMotor.setPower(backLeftPower / maxRawPower * driveScale);
        backRightMotor.setPower(backRightPower / maxRawPower * driveScale);

        telemetry.addData("Front Left Motor: ", frontLeftPower);
        telemetry.addData("Front Right Motor: ", frontRightPower);
        telemetry.addData("BackLeftMotor", backLeftPower);
        telemetry.addData("backRightPower", backRightPower);

        telemetry.addData("Shoot State", shootState);
        telemetry.addData("Launch RPM", launchMotor.getVelocity() / LAUNCH_TICKS_PER_REV * 60.0);

        telemetry.addData("open basket", openBasket);
        telemetry.addData("Lift Position", liftMotor.getCurrentPosition());
        telemetry.addData("Lift Velocity", liftMotor.getVelocity());
        telemetry.addData("Lift Power", liftMotor.getPower());
        telemetry.addData("Lift Mode", liftMotor.getMode());
        telemetry.addData("Lift Target", liftUp ? 669 : 0);
        telemetry.addData("liftUp", liftUp);
        telemetry.addData("homing", homing);
        telemetry.addData("Home Timer (s)", homing ? homeTimer.seconds() : 0.0);
        telemetry.addData("Stall Candidate",
                homing && homeTimer.seconds() > 0.4 && Math.abs(liftMotor.getVelocity()) < 10);
        telemetry.addData("Drive Scale", driveScale);
        telemetry.update();
    }
}
