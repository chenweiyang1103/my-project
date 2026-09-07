package com.exam.generator;

import com.exam.model.Question;

/**
 * 阅读理解题目生成器（每篇5道题）
 */
public class Reading5QuestionsGenerator {

    /**
     * 生成一篇包含5道题的阅读理解
     */
    public static Question generateReadingWith5Questions() {
        Question q = new Question();
        q.setType(1); // 单选题

        // 文章内容
        String article = "The Internet has revolutionized modern society in countless ways. Since its inception in the late 20th century, the World Wide Web has transformed how we communicate, work, learn, and entertain ourselves. Social media platforms have connected people across the globe, breaking down geographical barriers and enabling instant communication. E-commerce has revolutionized shopping, allowing consumers to purchase goods and services from anywhere at any time. Educational institutions have embraced online learning, providing access to knowledge that was previously limited to physical classrooms. The entertainment industry has also been transformed, with streaming services replacing traditional television and gaming platforms evolving to include massive multiplayer online experiences.";

        // 5个问题和选项
        String questionsAndOptions = "1. What is the main idea of the passage? A. The history of the internet B. The various ways the internet has transformed society C. Technical details about internet infrastructure D. Future predictions for internet technology " +
                "2. According to the passage, what has the internet done to communication? A. Made it slower and more expensive B. Connected people globally and enabled instant communication C. Replaced face-to-face interactions entirely D. Limited communication to text-based messages only " +
                "3. How has e-commerce changed shopping? A. It has made shopping more expensive B. It allows purchasing goods from anywhere at any time C. It has reduced the variety of available products D. It requires physical store visits " +
                "4. What change has occurred in education? A. Online learning has been eliminated B. Educational institutions have rejected technology C. Online learning has provided access to limited knowledge D. Online learning has provided access to knowledge previously limited to physical classrooms " +
                "5. How has the entertainment industry been transformed? A. Traditional television remains dominant B. Streaming services have replaced traditional television C. Gaming has remained unchanged D. Entertainment has become less popular";

        q.setTitle("【" + article + " " + questionsAndOptions + "】");
        q.setOptionA("The history of the internet");
        q.setOptionB("The various ways the internet has transformed society");
        q.setOptionC("Technical details about internet infrastructure");
        q.setOptionD("Future predictions for internet technology");
        q.setAnswer("B");
        q.setExplanation("文章主要讨论了互联网在通信、购物、教育和娱乐等多个方面对社会的影响。");
        q.setScore(25); // 5题，每题5分
        q.setCategory("英语阅读理解-互联网");
        return q;
    }

    /**
     * 生成科技主题的阅读理解（5道题）
     */
    public static Question generateTechReadingWith5Questions() {
        Question q = new Question();
        q.setType(1);

        String article = "Artificial Intelligence (AI) has emerged as one of the most transformative technologies of the 21st century. Machine learning algorithms, a subset of AI, enable computers to learn from data without being explicitly programmed. These algorithms can identify patterns, make predictions, and even perform tasks that were once thought to require human intelligence. Natural language processing allows machines to understand and generate human language, while computer vision enables machines to interpret and understand visual information. AI applications are now widespread, from recommendation systems on streaming platforms to autonomous vehicles and medical diagnosis tools. However, the rapid advancement of AI also raises important questions about privacy, job displacement, and ethical considerations in decision-making processes.";

        String questionsAndOptions = "1. What is Artificial Intelligence according to the passage? A. A type of computer hardware B. Software that requires human programming C. Technology that enables machines to learn and make decisions D. A programming language for data analysis " +
                "2. What can machine learning algorithms do? A. Only perform simple calculations B. Learn from data and identify patterns C. Replace all human workers immediately D. Understand emotions but not logic " +
                "3. What is natural language processing? A. The ability to translate languages B. The capability to understand and generate human language C. The skill to write computer programs D. The method to store text data " +
                "4. Where are AI applications currently used? A. Only in academic research B. In recommendation systems, autonomous vehicles, and medical diagnosis C. Exclusively in gaming D. Only in military applications " +
                "5. What concerns are raised about AI? A. It is too expensive to implement B. Questions about privacy, job displacement, and ethics C. It is not powerful enough D. It requires too much energy";

        q.setTitle("【" + article + " " + questionsAndOptions + "】");
        q.setOptionA("A type of computer hardware");
        q.setOptionB("Software that requires human programming");
        q.setOptionC("Technology that enables machines to learn and make decisions");
        q.setOptionD("A programming language for data analysis");
        q.setAnswer("C");
        q.setExplanation("人工智能是一种使机器能够学习和做出决策的技术。");
        q.setScore(25);
        q.setCategory("英语阅读理解-人工智能");
        return q;
    }

    /**
     * 生成环保主题的阅读理解（5道题）
     */
    public static Question generateEnvironmentalReadingWith5Questions() {
        Question q = new Question();
        q.setType(1);

        String article = "Climate change represents one of the most pressing challenges facing our planet today. Rising global temperatures, primarily caused by human activities such as burning fossil fuels, have led to significant environmental changes. Glaciers are melting at unprecedented rates, contributing to rising sea levels that threaten coastal communities. Extreme weather events, including hurricanes, droughts, and floods, have become more frequent and intense. These changes are disrupting ecosystems, affecting biodiversity, and threatening food security for millions of people. The scientific consensus is clear: urgent action is needed to reduce greenhouse gas emissions and transition to renewable energy sources. Individual actions, such as reducing energy consumption and adopting sustainable practices, can contribute to the solution, but systemic changes at governmental and industrial levels are essential for meaningful impact.";

        String questionsAndOptions = "1. What is the main cause of climate change according to the passage? A. Natural climate cycles B. Solar radiation changes C. Human activities like burning fossil fuels D. Volcanic eruptions " +
                "2. What are some effects of rising global temperatures? A. Cooler weather and more ice formation B. Glaciers melting and rising sea levels C. Stable coastal communities D. Decreased extreme weather events " +
                "3. How are extreme weather events changing? A. They are becoming less frequent B. They have become more frequent and intense C. They are only affecting certain regions D. They have disappeared completely " +
                "4. What is the impact on ecosystems? A. Ecosystems are improving B. They are being disrupted C. No impact is occurring D. Only land ecosystems are affected " +
                "5. What does the scientific consensus recommend? A. Continue with current practices B. Urgent action to reduce emissions and transition to renewable energy C. Wait for natural climate cycles to fix the problem D. Focus only on individual actions";

        q.setTitle("【" + article + " " + questionsAndOptions + "】");
        q.setOptionA("Natural climate cycles");
        q.setOptionB("Solar radiation changes");
        q.setOptionC("Human activities like burning fossil fuels");
        q.setOptionD("Volcanic eruptions");
        q.setAnswer("C");
        q.setExplanation("人为活动，如燃烧化石燃料，是全球变暖的主要原因。");
        q.setScore(25);
        q.setCategory("英语阅读理解-环保");
        return q;
    }

    /**
     * 生成教育主题的阅读理解（5道题）
     */
    public static Question generateEducationReadingWith5Questions() {
        Question q = new Question();
        q.setType(1);

        String article = "Online education has revolutionized the way people learn and access knowledge. Traditional classroom learning, while still valuable, is no longer the only option for education. Digital platforms offer unprecedented access to courses from prestigious institutions around the world, often at a fraction of the cost. Self-paced learning allows students to progress according to their own schedules, accommodating different learning styles and speeds. Interactive multimedia elements, including videos, simulations, and virtual labs, enhance the learning experience by providing engaging and practical demonstrations. Online forums and discussion boards facilitate peer-to-peer learning and collaboration. However, online education also presents challenges, including the need for self-discipline, potential feelings of isolation, and the digital divide that may exclude those without reliable internet access or technological devices.";

        String questionsAndOptions = "1. How has online education changed access to knowledge? A. It has made education more expensive B. It offers access to courses from prestigious institutions worldwide C. It limits access to only certain subjects D. It requires physical attendance at institutions " +
                "2. What advantage does self-paced learning offer? A. It forces students to keep up with faster learners B. It allows students to progress at their own pace C. It requires more classroom time D. It is only for advanced students " +
                "3. What interactive elements enhance online learning? A. Only text-based materials B. Videos, simulations, and virtual labs C. Only audio recordings D. Physical textbooks only " +
                "4. How does online education facilitate collaboration? A. Through in-person meetings only B. Via online forums and discussion boards C. By replacing all group work D. It eliminates the need for collaboration " +
                "5. What is one challenge of online education? A. It requires too much discipline B. Potential feelings of isolation C. It is too easy D. All students have reliable internet access";

        q.setTitle("【" + article + " " + questionsAndOptions + "】");
        q.setOptionA("It has made education more expensive");
        q.setOptionB("It offers access to courses from prestigious institutions worldwide");
        q.setOptionC("It limits access to only certain subjects");
        q.setOptionD("It requires physical attendance at institutions");
        q.setAnswer("B");
        q.setExplanation("在线教育让世界各地的学生都能获得著名机构提供的课程。");
        q.setScore(25);
        q.setCategory("英语阅读理解-教育");
        return q;
    }

    /**
     * 生成健康主题的阅读理解（5道题）
     */
    public static Question generateHealthReadingWith5Questions() {
        Question q = new Question();
        q.setType(1);

        String article = "Regular physical activity is one of the most important things you can do for your health. Exercise has been shown to have numerous benefits for both physical and mental well-being. Cardiovascular exercise, such as brisk walking, running, or swimming, strengthens the heart and improves circulation. Strength training helps build muscle mass and bone density, reducing the risk of osteoporosis. Flexibility exercises, like yoga or stretching, improve joint mobility and prevent injuries. Beyond physical benefits, exercise releases endorphins, which are natural mood elevators that help reduce stress and anxiety. Studies have also shown that regular physical activity can improve sleep quality, boost energy levels, and enhance cognitive function. The World Health Organization recommends at least 150 minutes of moderate-intensity aerobic activity or 75 minutes of vigorous-intensity aerobic activity per week, along with muscle-strengthening activities on two or more days per week.";

        String questionsAndOptions = "1. What is one benefit of cardiovascular exercise? A. It weakens the heart B. It strengthens the heart and improves circulation C. It only benefits mental health D. It increases body fat " +
                "2. What does strength training help with? A. Building muscle mass and bone density B. Only cardiovascular health C. Flexibility only D. Mental relaxation " +
                "3. What do flexibility exercises improve? A. Heart rate and blood pressure B. Joint mobility and prevent injuries C. Muscle strength only D. Mental clarity " +
                "4. How does exercise affect mental health? A. It increases stress and anxiety B. It releases endorphins that improve mood C. It has no effect on mental health D. It causes depression " +
                "5. How much exercise does WHO recommend per week? A. No exercise is needed B. At least 150 minutes of moderate-intensity aerobic activity or 75 minutes of vigorous-intensity aerobic activity C. Only 30 minutes per week D. Exercise is harmful";

        q.setTitle("【" + article + " " + questionsAndOptions + "】");
        q.setOptionA("It weakens the heart");
        q.setOptionB("It strengthens the heart and improves circulation");
        q.setOptionC("It only benefits mental health");
        q.setOptionD("It increases body fat");
        q.setAnswer("B");
        q.setExplanation("心血管运动能增强心脏并改善血液循环。");
        q.setScore(25);
        q.setCategory("英语阅读理解-健康");
        return q;
    }

    /**
     * 主方法 - 测试生成器
     */
    public static void main(String[] args) {
        System.out.println("=== 阅读理解题目生成器（每篇5题）===\n");

        Question reading1 = generateReadingWith5Questions();
        Question reading2 = generateTechReadingWith5Questions();
        Question reading3 = generateEnvironmentalReadingWith5Questions();
        Question reading4 = generateEducationReadingWith5Questions();
        Question reading5 = generateHealthReadingWith5Questions();

        printReadingQuestion(reading1, "互联网主题阅读理解");
        printReadingQuestion(reading2, "人工智能主题阅读理解");
        printReadingQuestion(reading3, "环保主题阅读理解");
        printReadingQuestion(reading4, "教育主题阅读理解");
        printReadingQuestion(reading5, "健康主题阅读理解");
    }

    /**
     * 打印阅读理解题目
     */
    private static void printReadingQuestion(Question q, String title) {
        System.out.println("=== " + title + " ===");
        System.out.println("分数：" + q.getScore());
        System.out.println("分类：" + q.getCategory());
        System.out.println("\n文章内容（前50字）：" +
            q.getTitle().substring(2, Math.min(52, q.getTitle().length())));
        System.out.println("选项A：" + q.getOptionA());
        System.out.println("选项B：" + q.getOptionB());
        System.out.println("选项C：" + q.getOptionC());
        System.out.println("选项D：" + q.getOptionD());
        System.out.println("答案：" + q.getAnswer());
        System.out.println("解析：" + q.getExplanation());
        System.out.println();
    }
}