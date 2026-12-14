package com.qiuxin.oj.judge;


/*
 * 判题文本策略：把"什么算相同"和"存多少"集中在一个类里。
 * 纯静态方法、不依赖 Spring，单元测试不用启动容器。
 */
public final class JudgeTextPolicy {

    private static final String TRUNCATED_MARK = "\n...[truncated]";

    private JudgeTextPolicy() {}

    /*
     * 归一化：
     * 1. 统一换行符，消除 Windows 与 Linux 的差异；
     * 2. 去掉每行末尾空格，程序多打的空格不算错；
     * 3. 去掉整体末尾的空行。
     * 故意不做：行首空格、行间空行、大小写。这些可能是有效内容，归一化过度会放过错误答案。
     */
    public static  String normalize(String text){
        if(text == null){
            return "";
        }
        String unified = text.replace("\r\n", "\n").replace('\r', '\n');
        String[] lines = unified.split("\n", -1);
        StringBuilder builder = new StringBuilder();
        for(int i = 0; i < lines.length; i++){
            if(i > 0){
                builder.append('\n');
            }
            builder.append(lines[i].stripTrailing());
        }
        return builder.toString().stripTrailing();
    }
    // 比较必须用完整输出，不能用截断后的文本，否则长输出的错误答案可能被判 AC。
    public static boolean matches(String expected,String actual){
        return normalize(expected).equals(normalize(actual));
    }

    // 只用于落库和展示：超过上限直接截断，并留下明确的标记。
    public static String truncate(String text, int maxChars){
        if(text == null){
            return null;
        }
        if(text.length() <= maxChars){
            return text;
        }

        return text.substring(0, maxChars) + TRUNCATED_MARK;
    }


}
