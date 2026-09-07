package com.exam.model;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 阅读理解题目解析器
 * 用于解析包含文章和多个问题的阅读理解题目
 */
public class ReadingComprehensionParser {

    /**
     * 阅读理解问题类
     */
    public static class ReadingQuestion {
        private int number;
        private String question;
        private String optionA;
        private String optionB;
        private String optionC;
        private String optionD;
        private String correctAnswer;

        // 构造方法
        public ReadingQuestion(int number, String question) {
            this.number = number;
            this.question = question;
        }

        // Getters and Setters
        public int getNumber() { return number; }
        public void setNumber(int number) { this.number = number; }

        public String getQuestion() { return question; }
        public void setQuestion(String question) { this.question = question; }

        public String getOptionA() { return optionA; }
        public void setOptionA(String optionA) { this.optionA = optionA; }

        public String getOptionB() { return optionB; }
        public void setOptionB(String optionB) { this.optionB = optionB; }

        public String getOptionC() { return optionC; }
        public void setOptionC(String optionC) { this.optionC = optionC; }

        public String getOptionD() { return optionD; }
        public void setOptionD(String optionD) { this.optionD = optionD; }

        public String getCorrectAnswer() { return correctAnswer; }
        public void setCorrectAnswer(String correctAnswer) { this.correctAnswer = correctAnswer; }

        @Override
        public String toString() {
            return number + ". " + question + "\n" +
                   "A. " + optionA + "\n" +
                   "B. " + optionB + "\n" +
                   "C. " + optionC + "\n" +
                   "D. " + optionD;
        }
    }

    /**
     * 解析阅读理解题目
     * @param question 题目对象
     * @return 包含文章和问题列表的解析结果
     */
    public static ReadingComprehensionResult parseReadingComprehension(Question question) {
        if (!question.isReadingComprehension()) {
            return null;
        }

        String title = question.getTitle();
        String result = title.substring(title.indexOf("【") + 2, title.indexOf("】"));
        String[] parts = result.split("\\d+\\.");

        // 提取文章
        String passage = parts[0].trim();

        // 提取问题和选项
        List<ReadingQuestion> questions = new ArrayList<>();
        Pattern questionPattern = Pattern.compile("(\\d+)\\s*\\.\\s*([^ABCD]+?)(?=\\s*\\d+\\s*\\.|\\s*[ABCD]\\s*\\.)");
        Matcher matcher = questionPattern.matcher(title);

        while (matcher.find()) {
            int questionNumber = Integer.parseInt(matcher.group(1));
            String questionText = matcher.group(2).trim();

            ReadingQuestion rq = new ReadingQuestion(questionNumber, questionText);

            // 查找该问题的选项
            Pattern optionPattern = Pattern.compile(String.format("%d\\.\\s*([^ABCD]+?)(?=\\s*[ABCD]\\s*\\.|\\s*%d\\s*\\.|$)", questionNumber, questionNumber + 1));
            Matcher optionMatcher = optionPattern.matcher(title.substring(matcher.end()));

            if (optionMatcher.find()) {
                String optionsSection = optionMatcher.group(1);

                // 提取A、B、C、D选项
                Pattern aPattern = Pattern.compile("A\\s*\\.\\s*([^BCD]+)");
                Matcher aMatcher = aPattern.matcher(optionsSection);
                if (aMatcher.find()) {
                    rq.setOptionA(aMatcher.group(1).trim());
                }

                Pattern bPattern = Pattern.compile("B\\s*\\.\\s*[^CD]+");
                Matcher bMatcher = bPattern.matcher(optionsSection);
                if (bMatcher.find()) {
                    String bText = bMatcher.group().trim();
                    if (bText.contains("A")) {
                        bText = bText.substring(bText.indexOf("B") + 2).trim();
                    }
                    rq.setOptionB(bText);
                }

                Pattern cPattern = Pattern.compile("C\\s*\\.\\s*[^D]+");
                Matcher cMatcher = cPattern.matcher(optionsSection);
                if (cMatcher.find()) {
                    String cText = cMatcher.group().trim();
                    if (cText.contains("B")) {
                        cText = cText.substring(cText.indexOf("C") + 2).trim();
                    }
                    rq.setOptionC(cText);
                }

                Pattern dPattern = Pattern.compile("D\\s*\\.\\s*[^\\s]+");
                Matcher dMatcher = dPattern.matcher(optionsSection);
                if (dMatcher.find()) {
                    String dText = dMatcher.group().trim();
                    if (dText.contains("C")) {
                        dText = dText.substring(dText.indexOf("D") + 2).trim();
                    }
                    rq.setOptionD(dText);
                }
            }

            questions.add(rq);
        }

        return new ReadingComprehensionResult(passage, questions);
    }

    /**
     * 阅读理解解析结果类
     */
    public static class ReadingComprehensionResult {
        private String passage;
        private List<ReadingQuestion> questions;

        public ReadingComprehensionResult(String passage, List<ReadingQuestion> questions) {
            this.passage = passage;
            this.questions = questions;
        }

        // Getters
        public String getPassage() { return passage; }
        public List<ReadingQuestion> getQuestions() { return questions; }
    }

    /**
     * 测试方法
     */
    public static void main(String[] args) {
        // 创建一个示例阅读理解题目
        Question readingQ = new Question();
        readingQ.setType(1);
        readingQ.setTitle("【The Internet has revolutionized modern society. People can now communicate instantly across the globe, access information from anywhere, and work remotely. This digital transformation has changed how we learn, shop, and entertain ourselves. However, it also brings challenges like privacy concerns and digital divide issues. 1. What is the main idea of the passage? A. The history of the internet B. The impact of the internet on society C. Technical details about the internet D. Future internet predictions 2. According to the passage, what is one challenge of the internet? A. Slow communication B. Privacy concerns C. Lack of information D. Poor entertainment options】");
        readingQ.setOptionA("The history of the internet");
        readingQ.setOptionB("The impact of the internet on society");
        readingQ.setOptionC("Technical details about the internet");
        readingQ.setOptionD("Future internet predictions");
        readingQ.setAnswer("B");
        readingQ.setExplanation("文章主要讨论了互联网对社会的广泛影响。");
        readingQ.setScore(5);

        // 解析阅读理解
        ReadingComprehensionResult result = parseReadingComprehension(readingQ);

        if (result != null) {
            System.out.println("文章内容：");
            System.out.println(result.getPassage());
            System.out.println("\n问题列表：");
            for (ReadingQuestion q : result.getQuestions()) {
                System.out.println("\n问题 " + q.getNumber() + ": " + q.getQuestion());
                System.out.println("A. " + q.getOptionA());
                System.out.println("B. " + q.getOptionB());
                System.out.println("C. " + q.getOptionC());
                System.out.println("D. " + q.getOptionD());
            }
        }
    }
}