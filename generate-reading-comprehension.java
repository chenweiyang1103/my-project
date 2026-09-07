package com.exam.generator;

import com.exam.model.Question;

/**
 * 阅读理解题目生成器
 * 生成包含一篇文章和多个问题的阅读理解题目
 */
public class ReadingComprehensionGenerator {

    /**
     * 生成简单的阅读理解题目（一篇文章，一个问题）
     */
    public static Question generateSimpleReading() {
        Question q = new Question();
        q.setType(1); // 单选题

        // 文章 + 问题 + 选项
        String title = "【The Internet has revolutionized modern society. People can now communicate instantly across the globe, access information from anywhere, and work remotely. This digital transformation has changed how we learn, shop, and entertain ourselves. However, it also brings challenges like privacy concerns and digital divide issues. 1. What is the main idea of the passage? A. The history of the internet B. The impact of the internet on society C. Technical details about the internet D. Future internet predictions】";

        q.setTitle(title);
        q.setOptionA("The history of the internet");
        q.setOptionB("The impact of the internet on society");
        q.setOptionC("Technical details about the internet");
        q.setOptionD("Future internet predictions");
        q.setAnswer("B");
        q.setExplanation("文章主要讨论了互联网对社会的广泛影响，包括沟通、信息获取和工作方式的改变。");
        q.setScore(5);
        q.setCategory("英语阅读理解");
        return q;
    }

    /**
     * 生成多问题的阅读理解题目
     */
    public static Question generateMultiQuestionReading() {
        Question q = new Question();
        q.setType(1); // 单选题

        // 文章 + 多个问题 + 选项
        String title = "【Climate change is one of the most pressing issues of our time. Rising global temperatures are causing glaciers to melt, sea levels to rise, and weather patterns to become more extreme. These changes are affecting ecosystems, agriculture, and human settlements worldwide. Scientists warn that urgent action is needed to reduce greenhouse gas emissions and adapt to the changes that are already happening. 1. What is causing climate change? A. Natural climate cycles B. Human activities that produce greenhouse gases C. Solar radiation changes D. Volcanic eruptions 2. What are some effects of climate change? A. Lower sea levels and milder weather B. Glaciers melting and sea levels rising C. Better agricultural yields D. Fewer extreme weather events 3. What do scientists recommend about climate change? A. Ignore it as it''s not serious B. Take urgent action to reduce emissions C. Wait for natural solutions D. Move to other planets】";

        q.setTitle(title);
        q.setOptionA("Natural climate cycles");
        q.setOptionB("Human activities that produce greenhouse gases");
        q.setOptionC("Solar radiation changes");
        q.setOptionD("Volcanic eruptions");
        q.setAnswer("B");
        q.setExplanation("文章指出人类活动产生的温室气体是导致气候变化的主要原因。");
        q.setScore(5);
        q.setCategory("英语阅读理解");
        return q;
    }

    /**
     * 生成科技主题的阅读理解
     */
    public static Question generateTechReading() {
        Question q = new Question();
        q.setType(1);

        String title = "【Artificial intelligence is transforming various aspects of our daily lives. From smart assistants like Siri and Alexa to recommendation algorithms on streaming platforms, AI is becoming increasingly integrated into our technology. Machine learning algorithms can analyze vast amounts of data to identify patterns and make predictions, helping businesses make better decisions and improving customer experiences. However, the rise of AI also raises important questions about privacy, job displacement, and ethical considerations. As AI continues to advance, society must balance the benefits with potential risks. 1. How is AI being used in daily life? A. Only in scientific research B. In smart assistants and recommendation systems C. Only in healthcare D. Only in education 2. What can machine learning algorithms do? A. Replace all human workers B. Analyze data and identify patterns C. Make decisions without any data D. Predict the future accurately 3. What concerns are raised about AI? A. It''s too expensive B. Privacy, job displacement, and ethics C. It''s not powerful enough D. It''s too complicated to use】";

        q.setTitle(title);
        q.setOptionA("Only in scientific research");
        q.setOptionB("In smart assistants and recommendation systems");
        q.setOptionC("Only in healthcare");
        q.setOptionD("Only in education");
        q.setAnswer("B");
        q.setExplanation("文章提到AI在日常生活中被用于智能助手和推荐系统。");
        q.setScore(5);
        q.setCategory("英语阅读理解");
        return q;
    }

    /**
     * 生成环保主题的阅读理解
     */
    public static Question generateEnvironmentalReading() {
        Question q = new Question();
        q.setType(1);

        String title = "【Renewable energy sources like solar, wind, and hydro power are becoming increasingly important in the fight against climate change. Unlike fossil fuels, these clean energy sources produce little to no greenhouse gas emissions during operation. Solar panels convert sunlight directly into electricity, wind turbines harness the power of moving air, and hydroelectric plants use flowing water to generate power. The transition to renewable energy is essential for reducing our carbon footprint and creating a sustainable future for generations to come. 1. What are renewable energy sources? A. Only fossil fuels B. Solar, wind, and hydro power C. Nuclear energy only D. Coal and oil 2. What is an advantage of renewable energy? A. They produce lots of greenhouse gases B. They help reduce carbon footprint C. They are more expensive than fossil fuels D. They are not reliable 3. Why is transition to renewable energy essential? A. Because fossil fuels are running out B. To reduce carbon footprint and ensure sustainability C. Because they are cheaper D. Because they require less maintenance】";

        q.setTitle(title);
        q.setOptionA("Only fossil fuels");
        q.setOptionB("Solar, wind, and hydro power");
        q.setOptionC("Nuclear energy only");
        q.setOptionD("Coal and oil");
        q.setAnswer("B");
        q.setExplanation("可再生能源包括太阳能、风能和水能等清洁能源。");
        q.setScore(5);
        q.setCategory("英语阅读理解");
        return q;
    }

    /**
     * 测试方法
     */
    public static void main(String[] args) {
        System.out.println("=== 阅读理解题目生成器 ===\n");

        // 生成各种阅读理解题目
        Question simpleReading = generateSimpleReading();
        Question multiQuestionReading = generateMultiQuestionReading();
        Question techReading = generateTechReading();
        Question envReading = generateEnvironmentalReading();

        // 打印生成的题目
        printReadingQuestion(simpleReading, "简单阅读理解");
        printReadingQuestion(multiQuestionReading, "多问题阅读理解");
        printReadingQuestion(techReading, "科技主题阅读");
        printReadingQuestion(envReading, "环保主题阅读");
    }

    /**
     * 打印阅读理解题目
     */
    private static void printReadingQuestion(Question q, String title) {
        System.out.println("=== " + title + " ===");
        System.out.println("标题：" + q.getTitle());
        System.out.println("选项A：" + q.getOptionA());
        System.out.println("选项B：" + q.getOptionB());
        System.out.println("选项C：" + q.getOptionC());
        System.out.println("选项D：" + q.getOptionD());
        System.out.println("答案：" + q.getAnswer());
        System.out.println("解析：" + q.getExplanation());
        System.out.println("分数：" + q.getScore());
        System.out.println("分类：" + q.getCategory());
        System.out.println();
    }
}