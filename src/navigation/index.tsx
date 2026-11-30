import React from 'react';
import {NavigationContainer, DefaultTheme, DarkTheme} from '@react-navigation/native';
import {createBottomTabNavigator} from '@react-navigation/bottom-tabs';
import {useTheme} from '../theme/ThemeProvider';
import HomeScreen from '../screens/HomeScreen';
import {makePlaceholder} from '../screens/Placeholder';

const Tab = createBottomTabNavigator();

const Companions = makePlaceholder('Companions', 'Character library arrives in Phase 3.');
const Reminders = makePlaceholder('Reminders', 'Reminder engine arrives in Phase 5.');
const Insights = makePlaceholder('Insights', 'Usage analytics arrive in Phase 4–6, from real recorded data only.');
const Settings = makePlaceholder('Settings', 'Settings arrive in Phase 7.');

export default function Navigation() {
  const {name, colors} = useTheme();
  const base = name === 'dark' ? DarkTheme : DefaultTheme;
  return (
    <NavigationContainer
      theme={{
        ...base,
        colors: {...base.colors, background: colors.bg, card: colors.surface, text: colors.text, primary: colors.primary, border: colors.border},
      }}>
      <Tab.Navigator screenOptions={{tabBarLabelStyle: {fontSize: 12, fontWeight: '600'}}}>
        <Tab.Screen name="Home" component={HomeScreen} />
        <Tab.Screen name="Companions" component={Companions} />
        <Tab.Screen name="Reminders" component={Reminders} />
        <Tab.Screen name="Insights" component={Insights} />
        <Tab.Screen name="Settings" component={Settings} />
      </Tab.Navigator>
    </NavigationContainer>
  );
}
