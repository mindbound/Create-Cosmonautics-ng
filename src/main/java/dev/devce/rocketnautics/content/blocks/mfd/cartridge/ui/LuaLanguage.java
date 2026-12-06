package dev.devce.rocketnautics.content.blocks.mfd.cartridge.ui;

import com.lowdragmc.lowdraglib2.gui.ui.elements.codeeditor.language.LanguageDefinition;
import com.lowdragmc.lowdraglib2.gui.ui.elements.codeeditor.language.TokenType;
import com.lowdragmc.lowdraglib2.gui.ui.elements.codeeditor.language.TokenTypes;

import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Lua for LDLib2's code editor: keywords, strings (quoted and long brackets), comments, numbers. The token names
 * are LDLib2's own, so its default colours apply. A new line is indented after one that opens a block.
 */
final class LuaLanguage extends LanguageDefinition {

    static final LuaLanguage INSTANCE = new LuaLanguage();

    /** A line that ends by opening a function: {@code function f(a)}, {@code local f = function()}. */
    private static final Pattern OPENS_FUNCTION = Pattern.compile("(^|.*[=(,{]\\s*|^local\\s+)function\\b.*\\)$");

    private LuaLanguage() {
        super("Lua", List.of(
                new TokenType("Comment").setPattern("--\\[(?<luaCommentEq>=*)\\[(.|\\R)*?\\]\\k<luaCommentEq>\\]|--.*$"),
                new TokenType("String").setPattern("\"(\\\\.|[^\"\\\\])*\"|'(\\\\.|[^'\\\\])*'|\\[(?<luaStringEq>=*)\\[(.|\\R)*?\\]\\k<luaStringEq>\\]"),
                TokenTypes.KEYWORD.createTokenType(List.of(
                        "and", "break", "do", "else", "elseif", "end", "false", "for", "function", "goto", "if", "in",
                        "local", "nil", "not", "or", "repeat", "return", "then", "true", "until", "while")),
                new TokenType("Number").setPattern("\\b(0[xX][0-9a-fA-F]+|\\d+(\\.\\d*)?([eE][+-]?\\d+)?)\\b|\\.\\d+\\b"),
                TokenTypes.IDENTIFIER,
                new TokenType("Operator").setPattern("[+\\-*/%^#=<>~.:]+"),
                TokenTypes.WHITESPACE,
                TokenTypes.OTHER),
                Set.of("then", "do", "else", "repeat", "{", "("));
    }

    @Override
    public boolean shouldIncreaseIndentation(String trimmedLine) {
        return super.shouldIncreaseIndentation(trimmedLine) || OPENS_FUNCTION.matcher(trimmedLine).matches();
    }
}
