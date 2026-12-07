package com.psq.plugin;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import org.junit.Test;

public class CalculatorTest
{
	@Test
	public void testBasicArithmetic()
	{
		assertEquals(7.0, Calculator.evaluate("3+4"), 0.0001);
		assertEquals(2.0, Calculator.evaluate("10-8"), 0.0001);
		assertEquals(6.0, Calculator.evaluate("3*2"), 0.0001);
		assertEquals(2.5, Calculator.evaluate("5/2"), 0.0001);
		assertEquals(1.0, Calculator.evaluate("7%3"), 0.0001);
	}

	@Test
	public void testPrecedenceAndParentheses()
	{
		assertEquals(11.0, Calculator.evaluate("3+4*2"), 0.0001);
		assertEquals(14.0, Calculator.evaluate("(3+4)*2"), 0.0001);
		assertEquals(-3.0, Calculator.evaluate("-(3)+0"), 0.0001);
		assertEquals(2.0, Calculator.evaluate("-2* -1"), 0.0001);
	}

	@Test
	public void testInvalidInput()
	{
		assertNull(Calculator.evaluate(null));
		assertNull(Calculator.evaluate(""));
		assertNull(Calculator.evaluate("abc"));
		assertNull(Calculator.evaluate("5-"));
		assertNull(Calculator.evaluate("(2+3"));
		assertNull(Calculator.evaluate("2++"));
	}

	@Test
	public void testDivisionByZero()
	{
		Double result = Calculator.evaluate("1/0");
		// IEEE 754: division by zero yields Infinity, which the panel rejects
		assertEquals(Double.POSITIVE_INFINITY, result, 0.0);
	}

	@Test
	public void testDeepNestingDoesNotCrash()
	{
		StringBuilder sb = new StringBuilder();
		for (int i = 0; i < 200; i++)
		{
			sb.append('(');
		}
		sb.append('1');
		for (int i = 0; i < 200; i++)
		{
			sb.append(')');
		}
		assertNull(Calculator.evaluate(sb.toString()));
	}
}
