package org.openmuc.framework.app.simpledemo;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
//import org.ejml.simple.SimpleMatrix;
//import org.apache.commons.math3.linear.MatrixUtils;
//import org.apache.commons.math3.linear.RealMatrix;


public class SoCEngine {
    private double C_NOMINAL_AH = 100; // Ah
    private static final Logger logger = LoggerFactory.getLogger(SimpleDemoApp.class);
    private static final double K_V_T = 0.0035;
    private static final double R1 = 0.00073;
    private static final double tau = 20;
    private static final double C1 = tau/R1;
    private static final double alpha_temp = 3.5*Math.pow(10, -3);
    
    
//    private static final EKFSoC ekfSoc = new EKFSoC(1, C_NOMINAL_AS, V_CUTOFF, V_FLOAT, R1, C1, alpha_temp,Math.pow(0.01,2));
	
//	private static final R0Estimator r0Estimator = new R0Estimator(30, 0.2, 0.0003, 0.0001, 0.0001, 0.5, 0.2);
	
    private EKFSoC ekfSoC;
    private R0Estimator r0Estimator;
    private final SocVoltageCurveDao socVoltageCurveDao = new SocVoltageCurveDao();
    private String strId;
    public double V_CUTOFF;
    public double V_FLOAT;
    public double usedQ;
    
    
	public SoCEngine(double Cnominal, double Vcutoff, double Vfloat) {
        this(Cnominal, Vcutoff, Vfloat, null);
    }

	public SoCEngine(double Cnominal, double Vcutoff, double Vfloat, String strId) {
        this.C_NOMINAL_AH = Cnominal;
        this.V_CUTOFF = Vcutoff;    
        this.V_FLOAT = Vfloat;
        this.strId = strId;
		ekfSoC = new EKFSoC(1,this.C_NOMINAL_AH, this.V_CUTOFF, this.V_FLOAT, R1, C1, alpha_temp,Math.pow(0.01,2));
		r0Estimator = new R0Estimator(30, 0.2, 0.0003, 0.0001, 0.0001, 0.5, 0.2);
		usedQ = 0.0;
	}
	
    public double initialSoCFromVoltage(double v){
        if (strId != null && !strId.trim().isEmpty()) {
            Double curveSoc = socVoltageCurveDao.estimateSoc(strId, v);
            if (curveSoc != null) {
                this.ekfSoC.setSoC(curveSoc);
                return curveSoc;
            }
        }
    	double soc = 0.0;
        if (!isFinite(v) || V_FLOAT <= V_CUTOFF) {
            soc = 0.0;
        } else if (v >= V_FLOAT) {
            soc =  1.0;
        } else if (v <= V_CUTOFF) {
            soc = 0.0;
        } else {
            // Linear interpolation between V_CUTOFF and V_FLOAT
            soc = clamp((v - V_CUTOFF) / (V_FLOAT - V_CUTOFF), 0.0, 1.0);
        }
        this.ekfSoC.setSoC(soc);
        return soc;
    }
    public double updatedSoC(double lastSoC, double current, double deltaTimeSeconds) {   
    	// logger.info("------------------ Updating SOC ----------------");
        double deltaSoC = (current * deltaTimeSeconds) / (C_NOMINAL_AH * 3600);
        // logger.info("Updating SOC: Last SoC = {} ------------> deltaSoC: {}", lastSoC, deltaSoC);
        double newSoC = lastSoC - deltaSoC;
        if (newSoC > 100.0) {
            return 100.0;
        } else if (newSoC < 0.0) {
            return 0.0;
        } else {
            return newSoC;
        }
    }
    
    public double updatedSoCEKF(double voltage, double current,double temperature, double detaTimeSeconds) {
		if (!isUsableMeasurement(voltage, current, temperature)) {
			return ekfSoC.getSoC();
		}
    	double R0 = r0Estimator.update(voltage, current);
    	
    	EKFSoC.Result result = ekfSoC.step(voltage, current, temperature, R0);
    	
    	// logger.info("SoC: {}, Vp: {}, y_pred: {}, nu: {}, R0: {}", result.SoC, result.Vp, result.y_pred, result.nu, result.R0_used);
    	
    	return result.SoC;
    }
    
    public static double updateVoltageWithTemp(double voltageT, double temperature) {
    	return voltageT - K_V_T*(temperature - 25);
    }

	public boolean isUsableMeasurement(double voltage, double current, double temperature) {
		return isFinite(voltage)
				&& isFinite(current)
				&& isFinite(temperature)
				&& V_FLOAT > V_CUTOFF
				&& voltage >= V_CUTOFF - 0.5
				&& voltage <= V_FLOAT + 0.5
				&& Math.abs(current) <= C_NOMINAL_AH * 5.0
				&& temperature >= -40.0
				&& temperature <= 100.0;
	}

	private static boolean isFinite(double value) {
		return !Double.isNaN(value) && !Double.isInfinite(value);
	}

	private static double clamp(double value, double min, double max) {
		return Math.max(min, Math.min(max, value));
	}

    public void setCnominal(double Cnominal) {
    	this.C_NOMINAL_AH = Cnominal;
    }
    public double getCnominal() {
    	return this.C_NOMINAL_AH;
    }
    public void setVcutoff(double Vcutoff) {
    	this.V_CUTOFF = Vcutoff;
    }
    public double getVcutoff() {
    	return this.V_CUTOFF;
    }
    public void setVfloat(double Vfloat) {
    	this.V_FLOAT = Vfloat;
    }
    public double getVfloat() {
    	return this.V_FLOAT;
    }
    public void setStrId(String strId) { this.strId = strId; }
}
