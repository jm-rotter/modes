package dev.rotj.modes;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/** The bored button's ideas. Add, change or delete lines freely; every one comes up once before any repeats. */
final class Prompts {
    static final String[] ALL = {
        // look around
        "Find three things here you would normally walk past.",
        "Pick one person nearby. Where are they going, and why?",
        "What is the oldest thing you can see right now?",
        "Look up. What is above eye level that you hadn't noticed?",
        "Close your eyes and count five different sounds.",
        "What would this place have looked like 100 years ago?",
        "Find something here that is badly designed. How would you fix it?",
        "Find something here that is really well made. What makes it good?",
        "Which building in sight would you live in, and on which floor?",
        "Take the scene in as if you had to draw it from memory tonight.",
        "What does it smell like here? What does it remind you of?",
        "Find every shade of one colour around you.",
        "If this were the first shot of a film, what happens next?",
        "What here would be hardest to explain to someone from 1900?",
        // think
        "What would you do with a completely free month?",
        "What's the best thing you've eaten lately, and why was it so good?",
        "What did you believe five years ago that you don't any more?",
        "How would you explain what you're working on to a 10-year-old?",
        "What's a small thing that went well today?",
        "If you could be great at one more thing in a year, what would it be?",
        "What have you been putting off? What is its first two-minute step?",
        "Which rule would you add to the world, and who would hate it?",
        "What would your perfect ordinary Tuesday look like?",
        "Which place would you go back to tomorrow, and what would you do first?",
        "What's a question you'd love to know the answer to? Guess first.",
        "What would you tell yourself from one year ago?",
        "What do you do differently from most people you know?",
        "Invent a business that could only work on this street.",
        "What would you want to remember about this week?",
        "What's something you changed your mind about recently?",
        "Name three things you'd miss if you moved away from where you live.",
        "What would you make if nobody ever had to see it?",
        // people
        "Which friend do you want to see more? What would you do together?",
        "Who helped you recently? How could you thank them?",
        "Think of someone you love. What's their best habit?",
        "What's the funniest thing a friend has said to you this month?",
        "Plan a dinner for four people who have never met. Who, and what do you cook?",
        "What would be a perfect small present for someone you're seeing soon?",
        "Smile at the next person you pass.",
        "Ask someone here a small question: what's good, where to go.",
        // do something
        "Take the next turn you've never taken, if you have the time.",
        "Stand on one leg until you've counted to 30. Now the other.",
        "Take ten slow breaths and notice where you feel them.",
        "Relax your shoulders, jaw and hands. Which one was tight?",
        "Walk for two minutes a little slower than everyone else.",
        "Do nothing at all for one minute. Really nothing.",
        "Guess how many steps it is to that corner. Then check.",
        "Hum a song you haven't heard in years.",
        "Find the nicest place to sit within two minutes of here.",
        "Drink some water, then look at the furthest thing you can see.",
        // play
        "Name an animal for every letter from A. How far do you get?",
        "Make up a six-word story about something you can see.",
        "Give this street a better name.",
        "Estimate: how many windows can you see?",
        "Choose a superpower that only works in this place.",
        "Turn the next sign you see into a film title.",
        "Three wishes, but each one has to be free. What are they?",
        "What would you put in a time capsule from today?",
    };

    /** Next idea: a shuffled round through all of them. */
    static String next(Context c) {
        SharedPreferences p = Modes.prefs(c);
        long seed = p.getLong("prompt_seed", 0);
        int i = p.getInt("prompt_i", ALL.length);
        if (i >= ALL.length) { seed = System.nanoTime(); i = 0; }
        List<Integer> order = new ArrayList<>();
        for (int k = 0; k < ALL.length; k++) order.add(k);
        Collections.shuffle(order, new Random(seed));
        p.edit().putLong("prompt_seed", seed).putInt("prompt_i", i + 1).apply();
        return ALL[order.get(i)];
    }
    private Prompts() {}
}
