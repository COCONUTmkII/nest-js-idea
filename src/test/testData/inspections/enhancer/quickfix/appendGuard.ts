import { CanActivate, Controller, ExecutionContext, UseGuards } from '@nestjs/common';

export class Roles<caret>Guard implements CanActivate {
    canActivate(context: ExecutionContext): boolean {
        return true;
    }
}

@Controller()
@UseGuards(AuthGuard)
export class UsersController {}

class AuthGuard implements CanActivate {
    canActivate(context: ExecutionContext): boolean {
        return true;
    }
}
