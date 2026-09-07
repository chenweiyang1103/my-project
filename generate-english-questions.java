package com.exam.generator;

import com.exam.model.Question;
import java.util.ArrayList;
import java.util.List;

/**
 * 英语题目生成器
 * 提供各种英语题型的示例数据和生成方法
 */
public class EnglishQuestionGenerator {

    /**
     * 生成阅读理解题目
     */
    public static Question generateReadingComprehension() {
        Question q = new Question();
        q.setType(1); // 单选题
        q.setTitle("【The rise of artificial intelligence has transformed many aspects of our daily lives. From voice assistants to recommendation systems, AI is becoming increasingly prevalent. Experts predict that by 2030, AI will be integrated into most industries, including healthcare, education, and transportation. 1. What is the main topic of the passage? A. The history of AI B. The future of AI in various industries C. The current applications of AI D. The ethical concerns about AI】");
        q.setOptionA("The history of AI");
        q.setOptionB("The future of AI in various industries");
        q.setOptionC("The current applications of AI");
        q.setOptionD("The ethical concerns about AI");
        q.setAnswer("B");
        q.setExplanation("文章主要讨论了AI在各个行业的未来应用，B选项最准确地概括了文章主旨。");
        q.setScore(5);
        q.setCategory("英语阅读理解");
        return q;
    }

    /**
     * 生成选词填空题目
     */
    public static Question generateWordCompletion() {
        Question q = new Question();
        q.setType(3); // 填空题
        q.setTitle("选词填空：[A] significant [B] essential [C] beneficial [D] harmful Regular exercise is ______ for maintaining good health.");
        q.setAnswer("B");
        q.setReferenceAnswer("essential");
        q.setExplanation("根据语境，锻炼对保持健康是"必要的"，essential最符合语境。");
        q.setScore(3);
        q.setCategory("英语词汇");
        return q;
    }

    /**
     * 生成翻译题目
     */
    public static Question generateTranslation() {
        Question q = new Question();
        q.setType(5); // 简答题
        q.setTitle("翻译：Education is the most powerful weapon which you can use to change the world. → 中译英");
        q.setAnswer("教育是你能用来改变世界最强大的武器。");
        q.setReferenceAnswer("Education is the most powerful weapon which you can use to change the world.");
        q.setExplanation("这是曼德拉的名言，强调教育的重要性。");
        q.setScore(10);
        q.setCategory("英语翻译");
        return q;
    }

    /**
     * 生成写作题目
     */
    public static Question generateWriting() {
        Question q = new Question();
        q.setType(5); // 简答题
        q.setTitle("写作：请写一篇不少于150词的英语短文，题目为'Is Technology Making Us More Alone?'。要求：1. 表达自己的观点；2. 给出具体例子；3. 结构清晰。");
        q.setReferenceAnswer("Technology has undoubtedly changed the way we communicate, but it is not necessarily making us more alone. On one hand, social media platforms allow us to connect with friends and family across the globe, breaking geographical barriers. Video calls enable face-to-face conversations even when we are miles apart. On the other hand, excessive use of technology can reduce face-to-face interactions, leading to feelings of isolation. However, the key is how we use technology. When used appropriately, technology enhances our connections rather than replacing them. Ultimately, technology is just a tool; it is up to us to use it in ways that foster meaningful human connections.");
        q.setExplanation("评分标准：内容（40%）、语言（30%）、结构（20%）、创新性（10%）");
        q.setScore(20);
        q.setCategory("英语写作");
        return q;
    }

    /**
     * 生成多选题（完形填空风格）
     */
    public static Question generateMultipleChoiceCloze() {
        Question q = new Question();
        q.setType(4); // 多选题
        q.setTitle("完成句子：She _____ to school yesterday because she was sick. The doctor said she _____ rest for three days. 1. go / goes / went / gone 2. need / needs / needed / needing");
        q.setOptionA("went");
        q.setOptionB("needed");
        q.setOptionC("go");
        q.setOptionD("needs");
        q.setAnswer("AB"); // 正确答案
        q.setExplanation("第一空：yesterday表示过去，用过去式went；第二空：主语she用单数动词needed。");
        q.setScore(6);
        q.setCategory("英语语法");
        return q;
    }

    /**
     * 生成判断题（英语语法）
     */
    public static Question generateEnglishGrammarJudge() {
        Question q = new Question();
        q.setType(2); // 判断题
        q.setTitle("判断：'I have been living in Beijing for ten years.' 这句话表示我从十年前开始一直住在北京，现在还住在北京。");
        q.setOptionA("对");
        q.setOptionB("错");
        q.setAnswer("对");
        q.setExplanation("现在完成进行时（have been living）表示从过去开始持续到现在的动作，符合题意。");
        q.setScore(3);
        q.setCategory("英语语法");
        return q;
    }

    /**
     * 批量生成英语题目
     */
    public static List<Question> generateEnglishQuestions() {
        List<Question> questions = new ArrayList<>();

        // 添加各种题型
        questions.add(generateReadingComprehension());
        questions.add(generateWordCompletion());
        questions.add(generateTranslation());
        questions.add(generateWriting());
        questions.add(generateMultipleChoiceCloze());
        questions.add(generateEnglishGrammarJudge());

        // 生成更多不同难度的题目
        for (int i = 0; i < 5; i++) {
            questions.add(generateReadingComprehension());
            questions.add(generateWordCompletion());
            questions.add(generateTranslation());
        }

        return questions;
    }

    /**
     * 根据类型生成题目
     */
    public static Question generateQuestionByType(String type) {
        switch (type.toLowerCase()) {
            case "reading":
                return generateReadingComprehension();
            case "word":
                return generateWordCompletion();
            case "translation":
                return generateTranslation();
            case "writing":
                return generateWriting();
            case "cloze":
                return generateMultipleChoiceCloze();
            case "grammar":
                return generateEnglishGrammarJudge();
            default:
                return generateReadingComprehension();
        }
    }

    /**
     * 主方法 - 测试生成器
     */
    public static void main(String[] args) {
        List<Question> questions = generateEnglishQuestions();

        System.out.println("Generated " + questions.size() + " English questions:");
        for (int i = 0; i < questions.size(); i++) {
            Question q = questions.get(i);
            System.out.println("\nQuestion " + (i + 1) + ":");
            System.out.println("Type: " + q.getEnglishTypeName());
            System.out.println("Title: " + q.getTitle());
            System.out.println("Answer: " + q.getAnswer());
            System.out.println("Score: " + q.getScore());
            System.out.println("Category: " + q.getCategory());
        }
    }
}