import React from 'react';
import {NavigationContainer, DefaultTheme, DarkTheme} from '@react-navigation/native';
import {createBottomTabNavigator} from '@react-navigation/bottom-tabs';
import {useTheme} from '../theme/ThemeProvider';
import {Icon, IconName} from '../components/Icon';
import HomeScreen from '../screens/HomeScreen';
import CompanionsScreen from '../screens/CompanionsScreen';
import RemindersScreen from '../screens/RemindersScreen';
import InsightsScreen from '../screens/InsightsScreen';
import SettingsScreen from '../screens/SettingsScreen';

const Tab = createBottomTabNavigator();
const ICONS: Record<string, IconName> = {Home: 'home', Companions: 'smile', Reminders: 'bell', Insights: 'chart', Settings: 'sliders'};

export default function Navigation() {
  const {name, colors} = useTheme();
  const base = name === 'dark' ? DarkTheme : DefaultTheme;
  return (
    <NavigationContainer theme={{...base, colors: {...base.colors, background: colors.bg, card: colors.surface, text: colors.text, primary: colors.primary, border: colors.border}}}>
      <Tab.Navigator
        screenOptions={({route}) => ({
          headerShown: false,
          tabBarActiveTintColor: colors.primary,
          tabBarInactiveTintColor: colors.textMuted,
          tabBarLabelStyle: {fontSize: 12, fontWeight: '600'},
          tabBarStyle: {backgroundColor: colors.surface, borderTopColor: colors.border},
          tabBarIcon: ({color, focused}) => <Icon name={ICONS[route.name]} size={24} color={color} strokeWidth={focused ? 2.5 : 2} />,
        })}>
        <Tab.Screen name="Home" component={HomeScreen} />
        <Tab.Screen name="Companions" component={CompanionsScreen} />
        <Tab.Screen name="Reminders" component={RemindersScreen} />
        <Tab.Screen name="Insights" component={InsightsScreen} />
        <Tab.Screen name="Settings" component={SettingsScreen} />
      </Tab.Navigator>
    </NavigationContainer>
  );
}
