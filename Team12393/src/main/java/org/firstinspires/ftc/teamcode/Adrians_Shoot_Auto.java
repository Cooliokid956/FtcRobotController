package org.firstinspires.ftc.teamcode;

import com.qualcomm.robotcore.eventloop.opmode.Autonomous;
import com.qualcomm.robotcore.eventloop.opmode.LinearOpMode;
import com.qualcomm.robotcore.hardware.CRServo;
import com.qualcomm.robotcore.hardware.DcMotor;
import com.qualcomm.robotcore.hardware.DcMotorEx;
import com.qualcomm.robotcore.hardware.DcMotorSimple;
import com.qualcomm.robotcore.util.ElapsedTime;

@Autonomous(name = "Adrians_Shoot_Auto")
public class Adrians_Shoot_Auto extends LinearOpMode {

    // ---- Shooter constants (same as BioBuzz TeleOp) ----
    private static final double LAUNCH_TICKS_PER_REV = 28;
    private static final double LAUNCH_TARGET_RPM = 3600;
    private static final double LAUNCH_TARGET_TPS = LAUNCH_TARGET_RPM / 60.0 * LAUNCH_TICKS_PER_REV;
    private static final double LAUNCH_TOLERANCE_TPS = 50;
    private static final double LAUNCH_DROP_TPS = 150;
    private static final double SIM_INTAKE_POWER = 0.2;
    private static final double SIM_BACKUP_TIME = 0.1;
    private static final double SIM_BACKUP_POWER = 0.4;

    // ---- TUNE THESE (all numbers are yours to fill in) ----
    private static final double DRIVE_POWER = .5;            // TODO 0..1, used for every encoder move
    private static final double SHOOT_TIMEOUT = 5;          // TODO seconds before a shoot() gives up
    private static final int TO_SHOOT_TICKS = 0;            // TODO drive from start to shooting spot
    private static final int TO_FLOWER_TICKS = 0;           // TODO drive from shooting spot to the flower
    private static final int PARK_TICKS = 0;                // TODO final move
    private static final int FIRST_SHOTS = 4;               // TODO balls to fire the first time
    private static final int SECOND_SHOTS = 0;              // TODO balls to fire the second time
    private static final double INTAKE_SECONDS = 0;         // TODO how long to run the intake at the flower

    private final ElapsedTime timer = new ElapsedTime();
    private enum ShootState { SPIN_UP, FEED, RECOVER }

    private DcMotorEx frontLeftMotor, frontRightMotor, backLeftMotor, backRightMotor;
    private DcMotorEx intakeMotor, shooterIntakeMotor, launchMotor;
    private CRServo leftServo, rightServo;

    @Override
    public void runOpMode() {
        initHardware();
        waitForStart();

        // ---- Auto sequence: edit/reorder freely ----
        shoot(FIRST_SHOTS);

        moveBackward(1000);
        moveRight(1200);
        moveBackward(3500);
        moveRight(1000);

        stopAll();
    }

    // ---------------- Setup ----------------
    private void initHardware() {
        frontLeftMotor = hardwareMap.get(DcMotorEx.class, "frontLeft");
        frontRightMotor = hardwareMap.get(DcMotorEx.class, "frontRight");
        backLeftMotor = hardwareMap.get(DcMotorEx.class, "backLeft");
        backRightMotor = hardwareMap.get(DcMotorEx.class, "backRight");
        intakeMotor = hardwareMap.get(DcMotorEx.class, "im");
        shooterIntakeMotor = hardwareMap.get(DcMotorEx.class, "sim");
        launchMotor = hardwareMap.get(DcMotorEx.class, "launchm");
        leftServo = hardwareMap.get(CRServo.class, "ls");
        rightServo = hardwareMap.get(CRServo.class, "rs");

        // Same directions as the TeleOp
        leftServo.setDirection(DcMotorSimple.Direction.REVERSE);
        frontLeftMotor.setDirection(DcMotorSimple.Direction.REVERSE);
        shooterIntakeMotor.setDirection(DcMotorSimple.Direction.REVERSE);
        launchMotor.setDirection(DcMotorSimple.Direction.REVERSE);

        shooterIntakeMotor.setZeroPowerBehavior(DcMotor.ZeroPowerBehavior.BRAKE);
        for (DcMotorEx m : drive()) {
            m.setZeroPowerBehavior(DcMotor.ZeroPowerBehavior.BRAKE);
            m.setMode(DcMotor.RunMode.STOP_AND_RESET_ENCODER);
        }
    }

    private DcMotorEx[] drive() {
        return new DcMotorEx[]{frontLeftMotor, frontRightMotor, backLeftMotor, backRightMotor};
    }

    // ---------------- Driving (kept from the old auto, using the TeleOp's mecanum mix) ----------------
    // Inputs use the same sign convention as the TeleOp: y = left_stick_y, x = -left_stick_x, turn = right_stick_x
    private void moveForward(int ticks)  { driveTicks(-1, 0, 0, ticks); }  // stick forward = negative y
    private void moveBackward(int ticks) { driveTicks(1, 0, 0, ticks); }
    private void moveLeft(int ticks)     { driveTicks(0, 1, 0, ticks); }   // stick left = negative stick x = positive x
    private void moveRight(int ticks)    { driveTicks(0, -1, 0, ticks); }
    private void turnRight(int ticks)    { driveTicks(0, 0, 1, ticks); }
    private void turnLeft(int ticks)     { driveTicks(0, 0, -1, ticks); }

    private void driveTicks(double y, double x, double turn, int ticks) {
        double[] mix = {y + x - turn, y - x + turn, y - x - turn, y + x + turn}; // fl, fr, bl, br
        DcMotorEx[] motors = drive();
        for (int i = 0; i < 4; i++) {
            motors[i].setTargetPosition(motors[i].getCurrentPosition() + (int) Math.round(mix[i] * ticks));
            motors[i].setMode(DcMotor.RunMode.RUN_TO_POSITION);
            motors[i].setPower(DRIVE_POWER);
        }
        while (opModeIsActive() && anyDriveBusy()) {
            telemetry.addData("FL", frontLeftMotor.getCurrentPosition());
            telemetry.addData("FR", frontRightMotor.getCurrentPosition());
            telemetry.addData("BL", backLeftMotor.getCurrentPosition());
            telemetry.addData("BR", backRightMotor.getCurrentPosition());
            telemetry.update();
        }
        for (DcMotorEx m : motors) m.setPower(0);
    }

    private boolean anyDriveBusy() {
        for (DcMotorEx m : drive()) if (m.isBusy()) return true;
        return false;
    }

    // ---------------- Intake ----------------
    private void intake(double seconds) {
        leftServo.setPower(1);
        rightServo.setPower(1);
        intakeMotor.setPower(1);
        shooterIntakeMotor.setPower(SIM_INTAKE_POWER);
        timer.reset();
        while (opModeIsActive() && timer.seconds() < seconds) {
            telemetry.addLine("Intaking");
            telemetry.update();
        }
        leftServo.setPower(0);
        rightServo.setPower(0);
        intakeMotor.setPower(0);
        shooterIntakeMotor.setPower(0);
    }

    // ---------------- Shooting (same state machine as the TeleOp, minus the trigger) ----------------
    // Fires `shots` balls, or gives up after SHOOT_TIMEOUT seconds. A shot is counted each time the
    // launch wheel bogs down (FEED -> RECOVER).
    private void shoot(int shots) {
        if (shots <= 0) return;

        launchMotor.setMode(DcMotor.RunMode.RUN_USING_ENCODER);
        launchMotor.setVelocity(LAUNCH_TARGET_TPS);
        intakeMotor.setPower(1);

        ShootState state = ShootState.SPIN_UP;
        int fired = 0;
        ElapsedTime shootTimer = new ElapsedTime();   // backup timing
        ElapsedTime totalTimer = new ElapsedTime();   // timeout

        while (opModeIsActive() && fired < shots && totalTimer.seconds() < SHOOT_TIMEOUT) {
            double velocity = launchMotor.getVelocity();
            boolean atSpeed = velocity >= LAUNCH_TARGET_TPS - LAUNCH_TOLERANCE_TPS;

            switch (state) {
                case SPIN_UP:
                    boolean backedUp = shootTimer.seconds() >= SIM_BACKUP_TIME;
                    shooterIntakeMotor.setPower(backedUp ? 0 : -SIM_BACKUP_POWER);
                    if (backedUp && atSpeed) {
                        shooterIntakeMotor.setPower(1);
                        state = ShootState.FEED;
                    }
                    break;

                case FEED:
                    if (velocity < LAUNCH_TARGET_TPS - LAUNCH_DROP_TPS) {
                        fired++;
                        shooterIntakeMotor.setPower(0);
                        state = ShootState.RECOVER;
                    }
                    break;

                case RECOVER:
                    shooterIntakeMotor.setPower(0);
                    if (atSpeed) {
                        shooterIntakeMotor.setPower(1);
                        state = ShootState.FEED;
                    }
                    break;
            }

            telemetry.addData("Shoot State", state);
            telemetry.addData("Fired", fired + " / " + shots);
            telemetry.addData("Launch RPM", velocity / LAUNCH_TICKS_PER_REV * 60.0);
            telemetry.update();
        }

        launchMotor.setVelocity(0);
        shooterIntakeMotor.setPower(0);
        intakeMotor.setPower(0);
    }

    private void stopAll() {
        for (DcMotorEx m : drive()) m.setPower(0);
        launchMotor.setVelocity(0);
        shooterIntakeMotor.setPower(0);
        intakeMotor.setPower(0);
        leftServo.setPower(0);
        rightServo.setPower(0);
    }
}