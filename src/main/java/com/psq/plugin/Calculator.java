package com.psq.plugin;

// Tiny recursive-descent evaluator for arithmetic expressions.
// Supports + - * / %, parentheses, decimals and unary minus.
public final class Calculator
{
	private final String input;
	private int pos;

	private Calculator(String input)
	{
		this.input = input;
	}

	public static Double evaluate(String expression)
	{
		if (expression == null || expression.trim().length() > 128)
		{
			return null;
		}
		try
		{
			Calculator calc = new Calculator(expression.trim());
			double result = calc.parseExpression();
			calc.skipWhitespace();
			return calc.pos == calc.input.length() ? result : null;
		}
		catch (RuntimeException e)
		{
			return null;
		}
	}

	private void skipWhitespace()
	{
		while (pos < input.length() && Character.isWhitespace(input.charAt(pos)))
		{
			pos++;
		}
	}

	private double parseExpression()
	{
		double value = parseTerm();
		while (true)
		{
			skipWhitespace();
			if (pos >= input.length())
			{
				return value;
			}
			char op = input.charAt(pos);
			if (op != '+' && op != '-')
			{
				return value;
			}
			pos++;
			double rhs = parseTerm();
			value = op == '+' ? value + rhs : value - rhs;
		}
	}

	private double parseTerm()
	{
		double value = parseFactor();
		while (true)
		{
			skipWhitespace();
			if (pos >= input.length())
			{
				return value;
			}
			char op = input.charAt(pos);
			if (op != '*' && op != '/' && op != '%')
			{
				return value;
			}
			pos++;
			double rhs = parseFactor();
			switch (op)
			{
				case '*': value *= rhs; break;
				case '/': value /= rhs; break;
				case '%': value %= rhs; break;
			}
		}
	}

	private double parseFactor()
	{
		skipWhitespace();
		if (pos >= input.length())
		{
			throw new IllegalArgumentException("unexpected end");
		}

		char c = input.charAt(pos);
		if (c == '-')
		{
			pos++;
			return -parseFactor();
		}
		if (c == '+')
		{
			pos++;
			return parseFactor();
		}
		if (c == '(')
		{
			pos++;
			double value = parseExpression();
			skipWhitespace();
			if (pos >= input.length() || input.charAt(pos) != ')')
			{
				throw new IllegalArgumentException("missing )");
			}
			pos++;
			return value;
		}

		int start = pos;
		while (pos < input.length())
		{
			char ch = input.charAt(pos);
			if ((ch >= '0' && ch <= '9') || ch == '.')
			{
				pos++;
			}
			else
			{
				break;
			}
		}
		if (start == pos)
		{
			throw new IllegalArgumentException("expected number");
		}
		return Double.parseDouble(input.substring(start, pos));
	}
}
