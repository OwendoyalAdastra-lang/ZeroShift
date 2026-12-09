package com.mypvpclient.setting;

import com.mypvpclient.module.Module;

public class NumberSetting extends Setting {
	private double value;
	private final double min;
	private final double max;
	private final double increment;

	public NumberSetting(String name, Module parent, double value, double min, double max, double increment) {
		super(name, parent);
		this.min = min;
		this.max = max;
		this.increment = increment;
		setValue(value);
	}

	public double getValue() {
		return value;
	}

	public void setValue(double next) {
		double snapped = next;
		if (increment > 0.0) {
			snapped = Math.round(next / increment) * increment;
			double scale = Math.round(1.0 / increment);
			if (scale > 0.0) {
				snapped = Math.round(snapped * scale) / scale;
			}
		}
		if (snapped < min) {
			snapped = min;
		} else if (snapped > max) {
			snapped = max;
		}
		value = snapped;
	}

	public double getMin() {
		return min;
	}

	public double getMax() {
		return max;
	}

	public double getIncrement() {
		return increment;
	}
}
